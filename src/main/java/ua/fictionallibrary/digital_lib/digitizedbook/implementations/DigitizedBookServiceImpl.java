package ua.fictionallibrary.digital_lib.digitizedbook.implementations;

import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.author.Author;
import ua.fictionallibrary.digital_lib.author.AuthorService;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.BookFilterOptions;
import ua.fictionallibrary.digital_lib.common.PageRequests;
import ua.fictionallibrary.digital_lib.common.ResourceTypeValidationStrategy;
import ua.fictionallibrary.digital_lib.digitizedbook.BookDigitizedEvent;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookDeletedEvent;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBook;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookRepository;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookService;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookRequest;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookResponse;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.MissingStorageFile;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.StoredFile;
import ua.fictionallibrary.digital_lib.filestorage.CoverImage;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.filestorage.FileValidator;
import ua.fictionallibrary.digital_lib.filestorage.StoredObject;
import ua.fictionallibrary.digital_lib.security.Viewer;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.user.LibraryCardService;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URL;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
public class DigitizedBookServiceImpl implements DigitizedBookService {
    private static final Sort DEFAULT_SORT = Sort.by("name");
    private static final Map<String, String> SORTABLE = Map.of("name", "name", "publishingYear", "publishingYear");
    private static final String FILTER_OPTIONS_CACHE = "digitized-book-filter-options";
    private static final String STORAGE_PREFIX = "digitized-books/";

    private final DigitizedBookRepository repository;
    private final ApplicationEventPublisher publisher;
    private final AuthorService authorService;
    private final FileValidator fileValidator;
    private final FileStorageService fileStorageService;
    private final LibraryCardService libraryCardService;
    private final Map<String, ResourceTypeValidationStrategy> strategies;
    private final Logger log = LoggerFactory.getLogger(DigitizedBookServiceImpl.class);

    public DigitizedBookServiceImpl(DigitizedBookRepository repository, ApplicationEventPublisher publisher, AuthorService authorService, FileValidator fileValidator, FileStorageService fileStorageService,
                                    LibraryCardService libraryCardService, List<ResourceTypeValidationStrategy> strategies) {
        this.repository = repository;
        this.publisher = publisher;
        this.authorService = authorService;
        this.fileValidator = fileValidator;
        this.fileStorageService = fileStorageService;
        this.libraryCardService = libraryCardService;
        this.strategies = strategies.stream()
                .collect(Collectors.toMap(ResourceTypeValidationStrategy::getResourceType, Function.identity()));
    }

    @Override
    @Transactional(readOnly = true)
    public DigitizedBookResponse getDigitizedBook(UUID id, @Nullable Viewer viewer) {
        boolean canReadCopyrighted = canReadCopyrighted(viewer);
        return toResponse(findOrThrow(id), canReadCopyrighted);
    }

    private DigitizedBook findOrThrow(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> new DataNotFoundException("Not found digitized book with id " + id));
    }

    @Override
    @Transactional(readOnly = true)
    @Cacheable(value = FILTER_OPTIONS_CACHE)
    public BookFilterOptions getFilterOptions() {
        return loadFilterOptions();
    }

    @Override
    @Transactional(readOnly = true)
    @CachePut(value = FILTER_OPTIONS_CACHE)
    public BookFilterOptions refreshFilterOptions() {
        return loadFilterOptions();
    }

    private BookFilterOptions loadFilterOptions() {
        return new BookFilterOptions(repository.findDistinctTopics(), repository.findDistinctLanguages(),
                repository.findDistinctResourceTypes());
    }

    @Override
    @Transactional(readOnly = true)
    public Page<DigitizedBookResponse> getAllDigitizedBooks(BookFilter filter, Pageable pageable, @Nullable Viewer viewer) {
        boolean canReadCopyrighted = canReadCopyrighted(viewer);
        Page<UUID> ids = repository.searchIds(filter, PageRequests.sorted(pageable, DEFAULT_SORT, SORTABLE));
        return PageRequests.loadInOrder(ids, repository::findAllWithAuthorsByIdIn, DigitizedBook::getId)
                .map(book -> toResponse(book, canReadCopyrighted));
    }

    @Override
    @Transactional(readOnly = true)
    public List<DigitizedBookResponse> getDigitizedBooks(Collection<UUID> ids, @Nullable Viewer viewer) {
        if (ids.isEmpty())
            return List.of();
        boolean canReadCopyrighted = canReadCopyrighted(viewer);
        return repository.findAllWithAuthorsByIdIn(ids).stream().map(book -> toResponse(book, canReadCopyrighted)).toList();
    }

    @Override
    @Transactional
    @AuditAction
    @CacheEvict(cacheNames = FILTER_OPTIONS_CACHE, allEntries = true)
    public DigitizedBookResponse addDigitizedBook(DigitizedBookRequest request, UUID physicalBookId, MultipartFile pdf,
                                                  MultipartFile cover) {
        validateResourceType(request);
        fileValidator.validatePdf(pdf);
        CoverImage coverImage = (cover != null && !cover.isEmpty()) ? fileValidator.prepareCover(cover) : null;
        String coverFormat = coverImage == null ? null : coverImage.contentType();
        String base = STORAGE_PREFIX + UUID.randomUUID();
        String pdfKey = base + "/book.pdf";
        String coverKey = coverFormat == null ? null : base + "/cover." + coverExtension(coverFormat);
        upload(pdfKey, pdf, "application/pdf");
        if (coverImage != null)
            upload(coverKey, coverImage);
        DigitizedBook entity = toEntity(request);
        entity.setPdfKey(pdfKey);
        entity.setCoverKey(coverKey);
        entity.setCoverContentType(coverFormat);
        DigitizedBook digitizedBook = repository.save(entity);
        publisher.publishEvent(new BookDigitizedEvent(
                digitizedBook.getId(),
                physicalBookId,
                digitizedBook.getName()
        ));
        return toResponse(digitizedBook, true);
    }

    private void upload(String key, CoverImage cover) {
        fileStorageService.store(key, new ByteArrayInputStream(cover.data()), cover.data().length, cover.contentType());
        deleteIfRolledBack(key);
    }

    private void upload(String key, MultipartFile file, String contentType) {
        try (InputStream in = file.getInputStream()) {
            fileStorageService.store(key, in, 0L, contentType);
        }
        catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        deleteIfRolledBack(key);
    }

    private void deleteIfRolledBack(String key) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCompletion(int status) {
                if (status == STATUS_ROLLED_BACK) {
                    try {
                        fileStorageService.delete(key);
                    }
                    catch (Exception e) {
                        log.warn("Could not clean up orphaned S3 object {}", key, e);
                    }
                }
            }
        });
    }

    @Override
    @Transactional
    @AuditAction
    @CacheEvict(cacheNames = FILTER_OPTIONS_CACHE, allEntries = true)
    public DigitizedBookResponse updateDigitizedBook(UUID id, DigitizedBookRequest request) {
        DigitizedBook book = repository.findById(id)
                .orElseThrow(() -> new DataNotFoundException("Failed to update, not found digitized book with id " + id));
        validateResourceType(request);
        book.setName(request.name());
        book.setAuthors(authorService.findOrCreate(request.authors()));
        book.setDescription(request.description());
        book.setTopic(request.topic());
        book.setPublishingYear(request.publishingYear());
        book.setLanguage(request.language());
        book.setResourceType(request.resourceType());
        book.setCopyrighted(request.isCopyrighted());
        return toResponse(repository.save(book), true);
    }

    @Override
    @Transactional
    @AuditAction
    public DigitizedBookResponse updateCover(UUID id, MultipartFile cover) {
        DigitizedBook book = findOrThrow(id);
        CoverImage coverImage = fileValidator.prepareCover(cover);
        String coverFormat = coverImage.contentType();
        String oldKey = book.getCoverKey();
        // new key per upload: the old object is kept until commit, so a rollback leaves the book with its old cover
        String folder = book.getPdfKey().substring(0, book.getPdfKey().lastIndexOf('/'));
        String coverKey = folder + "/cover-" + UUID.randomUUID() + "." + coverExtension(coverFormat);
        upload(coverKey, coverImage);
        book.setCoverKey(coverKey);
        book.setCoverContentType(coverFormat);
        DigitizedBook saved = repository.save(book);
        if (oldKey != null)
            deleteAfterCommit(List.of(oldKey));
        return toResponse(saved, true);
    }

    private static String coverExtension(String coverFormat) {
        return switch (coverFormat) {
            case "image/png" -> "png";
            case "image/webp" -> "webp";
            default -> "jpg";
        };
    }

    @Override
    @Transactional
    @AuditAction
    @CacheEvict(cacheNames = FILTER_OPTIONS_CACHE, allEntries = true)
    public void deleteDigitizedBook(UUID id) {
        DigitizedBook book = repository.findById(id).orElseThrow(() -> new DataNotFoundException("Failed to delete, not found digitized book with id " + id));
        List<String> keys = Stream.of(book.getPdfKey(), book.getCoverKey()).filter(Objects::nonNull).toList();

        repository.deleteById(id);
        publisher.publishEvent(new DigitizedBookDeletedEvent(id));
        deleteAfterCommit(keys);
    }

    private void deleteAfterCommit(List<String> keys) {
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                for (String key : keys) {
                    try {
                        fileStorageService.delete(key);
                    }
                    catch (Exception e) {
                        log.warn("Could not clean up orphaned S3 object {}", key, e);
                    }
                }
            }
        });
    }

    @Override
    public StoredFile getPdf(UUID id, @Nullable Viewer viewer) {
        DigitizedBook book = findOrThrow(id);
        if (book.isCopyrighted() && !canReadCopyrighted(viewer))
            throw new AccessDeniedException("Copyrighted book is available only to staff and readers with a library card");
        return new StoredFile(fileStorageService.load(book.getPdfKey()), "application/pdf");
    }

    @Override
    public URL getPdfDownloadUrl(UUID id, Duration ttl) {
        return fileStorageService.presignedUrl(findOrThrow(id).getPdfKey(), ttl);
    }

    @Override
    public StoredFile getCover(UUID id) {
        DigitizedBook book = findOrThrow(id);
        if (book.getCoverKey() == null)
            throw new DataNotFoundException("Digitized book with id " + id + " has no cover");
        return new StoredFile(fileStorageService.load(book.getCoverKey()), book.getCoverContentType());
    }

    @Override
    public boolean exists(UUID id) {
        return repository.existsById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public void cleanupOrphanedFiles(Duration minAge) {
        log.info("Storage orphan cleanup started (min age {})", minAge);
        Set<String> referenced = new HashSet<>(repository.findAllPdfKeys());
        referenced.addAll(repository.findAllCoverKeys());
        Instant cutoff = Instant.now().minus(minAge);
        List<String> orphans = fileStorageService.list(STORAGE_PREFIX).stream()
                .filter(o -> !referenced.contains(o.key()) && o.lastModified().isBefore(cutoff))
                .map(StoredObject::key)
                .toList();
        int deleted = 0;
        for (String key : orphans) {
            try {
                fileStorageService.delete(key);
                deleted++;
                log.debug("Deleted orphaned S3 object {}", key);
            }
            catch (Exception e) {
                log.warn("Could not delete orphaned S3 object {}", key, e);
            }
        }
        log.info("Storage orphan cleanup finished: found {}, deleted {}, failed {}",
                orphans.size(), deleted, orphans.size() - deleted);
    }

    @Override
    @Transactional(readOnly = true)
    public List<MissingStorageFile> checkStorageIntegrity() {
        log.info("Storage integrity check started");
        List<DigitizedBook> books = repository.findAll();
        List<MissingStorageFile> missing = new ArrayList<>();
        for (DigitizedBook book : books) {
            for (String key : Stream.of(book.getPdfKey(), book.getCoverKey()).filter(Objects::nonNull).toList()) {
                if (!fileStorageService.exists(key)) {
                    log.warn("Digitized book {} '{}' is missing S3 object {}", book.getId(), book.getName(), key);
                    missing.add(new MissingStorageFile(book.getId(), book.getName(), key));
                }
            }
        }
        log.info("Storage integrity check finished: {} books checked, {} files missing", books.size(), missing.size());
        return missing;
    }

    private DigitizedBook toEntity(DigitizedBookRequest request) {
        return new DigitizedBook(request.name(), authorService.findOrCreate(request.authors()), request.description(),
                request.topic(), request.publishingYear(), request.language(), request.resourceType(),
                request.isCopyrighted());
    }

    private boolean canReadCopyrighted(@Nullable Viewer viewer) {
        if (viewer == null) return false;
        return viewer.isStaff() || viewer.has(UserRole.READER) && libraryCardService.exists(viewer.userId());
    }

    private DigitizedBookResponse toResponse(DigitizedBook entity, boolean canReadCopyrighted) {
        List<String> authors = entity.getAuthors().stream().map(Author::getName).toList();
        String base = "/api/v1/digitized-books/" + entity.getId();
        boolean canRead = !entity.isCopyrighted() || canReadCopyrighted;
        return new DigitizedBookResponse(entity.getId(), entity.getName(), authors, entity.getDescription(),
                entity.getTopic(), entity.getPublishingYear(), entity.getLanguage(), entity.getResourceType(),
                entity.isCopyrighted(), entity.getCoverKey() == null ? null : coverUrl(base, entity.getCoverKey()),
                canRead ? base + "/pdf" : null, canRead);
    }


    // same rule as for physical books: unknown types are checked as "Книга"
    private void validateResourceType(DigitizedBookRequest request) {
        strategies.getOrDefault(request.resourceType(), strategies.get("Книга"))
                .validateResourceType(request.publishingYear());
    }

    // the key changes with every replaced cover, so the URL does too: browsers reuse an image already
    // loaded for the same URL within the page, even with no-store, and would keep showing the old cover
    private static String coverUrl(String base, String coverKey) {
        return base + "/cover?v=" + Integer.toHexString(coverKey.hashCode());
    }
}
