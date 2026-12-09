package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import ua.fictionallibrary.digital_lib.author.Author;
import ua.fictionallibrary.digital_lib.common.BookFilter;
import ua.fictionallibrary.digital_lib.common.ModernBookValidationStrategy;
import ua.fictionallibrary.digital_lib.common.OldBookValidationStrategy;
import ua.fictionallibrary.digital_lib.author.AuthorService;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBook;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookRepository;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookRequest;
import ua.fictionallibrary.digital_lib.digitizedbook.implementations.DigitizedBookServiceImpl;
import ua.fictionallibrary.digital_lib.exception.IllegalResourceTypeException;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.filestorage.CoverImage;
import ua.fictionallibrary.digital_lib.filestorage.FileValidator;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.security.Viewer;
import ua.fictionallibrary.digital_lib.user.LibraryCardService;
import ua.fictionallibrary.digital_lib.user.UserRole;
import org.springframework.security.access.AccessDeniedException;
import ua.fictionallibrary.digital_lib.digitizedbook.BookDigitizedEvent;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookDeletedEvent;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.DigitizedBookResponse;

import ch.qos.logback.classic.Level;
import ua.fictionallibrary.digital_lib.filestorage.StoredObject;
import ua.fictionallibrary.digital_lib.support.LogCapture;

import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.verify;

@ExtendWith(MockitoExtension.class)
class DigitizedBookServiceImplTest {
    @Mock
    DigitizedBookRepository repository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    AuthorService authorService;
    @Mock
    FileValidator fileValidator;
    @Mock
    FileStorageService fileStorageService;
    @Mock
    LibraryCardService libraryCardService;

    DigitizedBookServiceImpl service;

    private static final Viewer STAFF = new Viewer(UUID.randomUUID(), Set.of(UserRole.DIGITAL_ARCHIVE_DEPARTMENT));

    @BeforeEach
    void setUp() {
        TransactionSynchronizationManager.initSynchronization();
        service = new DigitizedBookServiceImpl(repository, eventPublisher, authorService, fileValidator, fileStorageService,
                libraryCardService, List.of(new ModernBookValidationStrategy(), new OldBookValidationStrategy()));
    }

    @AfterEach
    void tearDown() {
        if (TransactionSynchronizationManager.isSynchronizationActive())
            TransactionSynchronizationManager.clearSynchronization();
    }

    private DigitizedBookRequest request() {
        return new DigitizedBookRequest("King Arthur in Cornwall", List.of("Dickinson W. Howship"),
                "The book explores the existence and life of King Arthur", "Історична",
                Year.of(1820), "eng", "Стародрук", false,
                UUID.randomUUID());
    }

    private DigitizedBook entity() {
        return new DigitizedBook("King Arthur in Cornwall", Set.of(new Author("Dickinson W. Howship")),
                "The book explores the existence and life of King Arthur", "Історична",
                Year.of(1820), "eng", "Стародрук", false);
    }

    private MockMultipartFile pdfFile() {
        return new MockMultipartFile("pdf", "book.pdf", "application/pdf", "%PDF-1.4 test".getBytes());
    }

    private MockMultipartFile coverFile() {
        return new MockMultipartFile("cover", "cover.png", "image/png", new byte[]{1, 2, 3});
    }

    private void fireSynchronizations(int status) {
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> s.afterCompletion(status));
    }

    private void fireCommit() {
        TransactionSynchronizationManager.getSynchronizations().forEach(s -> {
            s.afterCommit();
            s.afterCompletion(TransactionSynchronization.STATUS_COMMITTED);
        });
    }

    @Test
    void addDigitizedBook_successfullyAddsAndPublishesEvent() {
        DigitizedBookRequest request = request();
        MockMultipartFile pdf = pdfFile();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenReturn(new CoverImage(new byte[]{1, 2, 3}, "image/png"));
        when(authorService.findOrCreate(request.authors())).thenReturn(Set.of(new Author("Dickinson W. Howship")));
        when(repository.save(any(DigitizedBook.class))).thenAnswer(inv -> inv.getArgument(0));

        DigitizedBookResponse response = service.addDigitizedBook(request, request.physicalBookId(), pdf, cover);
        assertThat(response).isNotNull();
        assertThat(response.name()).isEqualTo("King Arthur in Cornwall");
        assertThat(response.authors()).isEqualTo(List.of("Dickinson W. Howship"));
        assertThat(response.description()).isEqualTo("The book explores the existence and life of King Arthur");
        assertThat(response.topic()).isEqualTo("Історична");
        assertThat(response.publishingYear()).isEqualTo(Year.of(1820));
        assertThat(response.language()).isEqualTo("eng");
        assertThat(response.resourceType()).isEqualTo("Стародрук");
        assertThat(response.isCopyrighted()).isFalse();
        assertThat(response.coverUrl()).startsWith("/api/v1/digitized-books/" + response.id() + "/cover?v=");
        assertThat(response.pdfUrl()).isEqualTo("/api/v1/digitized-books/" + response.id() + "/pdf");

        verify(fileValidator).validatePdf(pdf);
        verify(fileValidator).prepareCover(cover);

        ArgumentCaptor<String> keyCaptor = ArgumentCaptor.forClass(String.class);
        verify(fileStorageService).store(keyCaptor.capture(), any(), anyLong(), eq("application/pdf"));
        String pdfKey = keyCaptor.getValue();
        assertThat(pdfKey.startsWith("digitized-books/")).isTrue();
        assertThat(pdfKey.endsWith("/book.pdf")).isTrue();

        verify(fileStorageService).store(keyCaptor.capture(), any(), anyLong(), eq("image/png"));
        String coverKey = keyCaptor.getValue();
        assertThat(coverKey.endsWith("/cover.png")).isTrue();
        assertThat(coverKey.substring(0, coverKey.lastIndexOf('/')))
                .isEqualTo(pdfKey.substring(0, pdfKey.lastIndexOf('/')));

        ArgumentCaptor<DigitizedBook> savedCaptor = ArgumentCaptor.forClass(DigitizedBook.class);
        verify(repository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getPdfKey()).isEqualTo(pdfKey);
        assertThat(savedCaptor.getValue().getCoverKey()).isEqualTo(coverKey);
        assertThat(savedCaptor.getValue().getCoverContentType()).isEqualTo("image/png");

        ArgumentCaptor<BookDigitizedEvent> eventCaptor = ArgumentCaptor.forClass(BookDigitizedEvent.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue().digitizedId()).isEqualTo(response.id());
        assertThat(eventCaptor.getValue().physicalId()).isEqualTo(request.physicalBookId());
        assertThat(eventCaptor.getValue().bookName()).isEqualTo(request.name());

        fireSynchronizations(TransactionSynchronization.STATUS_COMMITTED);
        verify(fileStorageService, never()).delete(anyString());
    }

    @Test
    void addDigitizedBook_withoutCover_uploadsOnlyPdfAndHasNoCoverUrl() {
        DigitizedBookRequest request = request();
        when(repository.save(any(DigitizedBook.class))).thenAnswer(inv -> inv.getArgument(0));

        DigitizedBookResponse response = service.addDigitizedBook(request, request.physicalBookId(), pdfFile(), null);

        assertThat(response.coverUrl()).isNull();
        assertThat(response.pdfUrl()).isEqualTo("/api/v1/digitized-books/" + response.id() + "/pdf");
        verify(fileValidator, never()).prepareCover(any());
        verify(fileStorageService, times(1)).store(anyString(), any(), anyLong(), eq("application/pdf"));
        verify(fileStorageService, times(1)).store(anyString(), any(), anyLong(), anyString());

        ArgumentCaptor<DigitizedBook> savedCaptor = ArgumentCaptor.forClass(DigitizedBook.class);
        verify(repository).save(savedCaptor.capture());
        assertThat(savedCaptor.getValue().getCoverKey()).isNull();
        assertThat(savedCaptor.getValue().getCoverContentType()).isNull();
    }

    @Test
    void addDigitizedBook_invalidPdf_doesNotUploadOrSave() {
        DigitizedBookRequest request = request();
        MockMultipartFile pdf = pdfFile();
        doThrow(new InvalidUploadException("File is not a valid PDF")).when(fileValidator).validatePdf(pdf);

        assertThatExceptionOfType(InvalidUploadException.class)
                .isThrownBy(() -> service.addDigitizedBook(request, request.physicalBookId(), pdf, null));

        verifyNoInteractions(fileStorageService, repository, eventPublisher);
    }

    @Test
    void addDigitizedBook_whenSaveFailsAndTransactionRollsBack_deletesUploadedFiles() {
        DigitizedBookRequest request = request();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenReturn(new CoverImage(new byte[]{1, 2, 3}, "image/png"));
        when(repository.save(any(DigitizedBook.class))).thenThrow(new RuntimeException("db down"));

        assertThatExceptionOfType(RuntimeException.class)
                .isThrownBy(() -> service.addDigitizedBook(request, request.physicalBookId(), pdfFile(), cover));

        ArgumentCaptor<String> uploadedKeys = ArgumentCaptor.forClass(String.class);
        verify(fileStorageService, times(2)).store(uploadedKeys.capture(), any(), anyLong(), anyString());
        verify(eventPublisher, never()).publishEvent(any());

        fireSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK);

        for (String key : uploadedKeys.getAllValues()) {
            verify(fileStorageService).delete(key);
        }
    }

    @Test
    void getDigitizedBook_returnsCorrectDTO(){
        DigitizedBook book = entity();
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), null);
        assertThat(response).isNotNull();
        assertThat(response.id()).isEqualTo(book.getId());
        assertThat(response.name()).isEqualTo("King Arthur in Cornwall");
        assertThat(response.authors()).isEqualTo(List.of("Dickinson W. Howship"));
        assertThat(response.description()).isEqualTo("The book explores the existence and life of King Arthur");
        assertThat(response.topic()).isEqualTo("Історична");
        assertThat(response.publishingYear()).isEqualTo(Year.of(1820));
        assertThat(response.language()).isEqualTo("eng");
        assertThat(response.resourceType()).isEqualTo("Стародрук");
        assertThat(response.isCopyrighted()).isFalse();
        assertThat(response.coverUrl()).isNull();
        assertThat(response.pdfUrl()).isEqualTo("/api/v1/digitized-books/" + book.getId() + "/pdf");

        verify(repository).findById(book.getId());
    }

    @Test
    void getDigitizedBook_withCover_returnsCoverUrl() {
        DigitizedBook book = entity();
        book.setCoverKey("digitized-books/abc/cover.jpg");
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), null);

        assertThat(response.coverUrl()).startsWith("/api/v1/digitized-books/" + book.getId() + "/cover?v=");
    }

    @Test
    void getDigitizedBook_copyrightedWithoutAccess_hidesPdf() {
        DigitizedBook book = entity();
        book.setCopyrighted(true);
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), null);

        assertThat(response.canRead()).isFalse();
        assertThat(response.pdfUrl()).isNull();
        assertThat(response.name()).isEqualTo(book.getName());
    }

    @Test
    void getDigitizedBook_copyrightedWithAccess_returnsPdf() {
        DigitizedBook book = entity();
        book.setCopyrighted(true);
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), STAFF);

        assertThat(response.canRead()).isTrue();
        assertThat(response.pdfUrl()).isEqualTo("/api/v1/digitized-books/" + book.getId() + "/pdf");
    }

    private DigitizedBook givenCopyrightedBook() {
        DigitizedBook book = entity();
        book.setCopyrighted(true);
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));
        return book;
    }

    @Test
    void getDigitizedBook_copyrighted_readerWithoutCard_cannotRead() {
        DigitizedBook book = givenCopyrightedBook();
        Viewer reader = new Viewer(UUID.randomUUID(), Set.of(UserRole.READER));
        when(libraryCardService.exists(reader.userId())).thenReturn(false);

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), reader);

        assertThat(response.canRead()).isFalse();
        assertThat(response.pdfUrl()).isNull();
    }

    @Test
    void getDigitizedBook_copyrighted_readerWithCard_canRead() {
        DigitizedBook book = givenCopyrightedBook();
        Viewer reader = new Viewer(UUID.randomUUID(), Set.of(UserRole.READER));
        when(libraryCardService.exists(reader.userId())).thenReturn(true);

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), reader);

        assertThat(response.canRead()).isTrue();
        assertThat(response.pdfUrl()).isNotNull();
    }

    @Test
    void getDigitizedBook_copyrighted_staffCanReadWithoutCard() {
        DigitizedBook book = givenCopyrightedBook();

        assertThat(service.getDigitizedBook(book.getId(), STAFF).canRead()).isTrue();
        verify(libraryCardService, never()).exists(any());
    }

    @Test
    void getPdf_copyrighted_anonymousAndReaderWithoutCard_areDenied() {
        DigitizedBook book = givenCopyrightedBook();
        Viewer reader = new Viewer(UUID.randomUUID(), Set.of(UserRole.READER));
        when(libraryCardService.exists(reader.userId())).thenReturn(false);

        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> service.getPdf(book.getId(), null));
        assertThatExceptionOfType(AccessDeniedException.class).isThrownBy(() -> service.getPdf(book.getId(), reader));
        verify(fileStorageService, never()).load(any());
    }

    @Test
    void getPdf_copyrighted_staffGetsFile() {
        DigitizedBook book = givenCopyrightedBook();
        book.setPdfKey("digitized-books/abc/book.pdf");

        assertThat(service.getPdf(book.getId(), STAFF).contentType()).isEqualTo("application/pdf");
        verify(fileStorageService).load("digitized-books/abc/book.pdf");
    }

    @Test
    void getDigitizedBook_freeBookWithoutAccess_returnsPdf() {
        DigitizedBook book = entity();
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        DigitizedBookResponse response = service.getDigitizedBook(book.getId(), null);

        assertThat(response.canRead()).isTrue();
        assertThat(response.pdfUrl()).isNotNull();
    }

    @Test
    void getDigitizedBook_throwsOnUnknownBook(){
        when(repository.findById(any())).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> service.getDigitizedBook(UUID.randomUUID(), null));

        verify(repository).findById(any());
    }

    @Test
    void getAllDigitizedBooks_returnsAllBooks() {
        DigitizedBook book1 = entity();
        DigitizedBook book2 = entity();
        ReflectionTestUtils.setField(book1, "id", UUID.randomUUID());
        ReflectionTestUtils.setField(book2, "id", UUID.randomUUID());
        when(repository.searchIds(eq(BookFilter.NONE), any()))
                .thenAnswer(inv -> new PageImpl<>(List.of(book1.getId(), book2.getId()), inv.getArgument(1), 5));
        // returned out of order: the service must keep the order of the id page
        when(repository.findAllWithAuthorsByIdIn(any())).thenReturn(List.of(book2, book1));

        Page<DigitizedBookResponse> page = service.getAllDigitizedBooks(BookFilter.NONE, PageRequest.of(0, 2), null);
        List<DigitizedBookResponse> responses = page.getContent();

        assertThat(responses.size()).isEqualTo(2);
        assertThat(page.getTotalElements()).isEqualTo(5);
        assertThat(responses.get(0).id()).isEqualTo(book1.getId());
        assertThat(responses.get(1).id()).isEqualTo(book2.getId());
        assertThat(responses.get(0).name()).isEqualTo(book1.getName());
        assertThat(responses.get(1).name()).isEqualTo(book2.getName());

        ArgumentCaptor<Pageable> pageable = ArgumentCaptor.forClass(Pageable.class);
        verify(repository).searchIds(eq(BookFilter.NONE), pageable.capture());
        assertThat(pageable.getValue().getSort()).isEqualTo(Sort.by("name").and(Sort.by("id")));
    }

    @Test
    void getAllDigitizedBooks_returnsEmptyList() {
        when(repository.searchIds(eq(BookFilter.NONE), any())).thenReturn(Page.empty());

        Page<DigitizedBookResponse> responses = service.getAllDigitizedBooks(BookFilter.NONE, PageRequest.of(0, 20), null);

        assertThat(responses.isEmpty()).isTrue();
    }

    @Test
    void updateDigitizedBook_throwsOnUnknownBook() {
        DigitizedBook book = entity();
        DigitizedBookRequest request = request();
        when(repository.findById(book.getId())).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> service.updateDigitizedBook(book.getId(), request));

        verify(repository, never()).save(any());
    }

    @Test
    void deleteDigitizedBook_deletesRowAndFiles() {
        UUID id = UUID.randomUUID();
        DigitizedBook book = entity();
        book.setPdfKey("digitized-books/abc/book.pdf");
        book.setCoverKey("digitized-books/abc/cover.png");
        when(repository.findById(id)).thenReturn(Optional.of(book));

        service.deleteDigitizedBook(id);
        fireCommit();

        verify(repository).deleteById(id);
        verify(eventPublisher).publishEvent(new DigitizedBookDeletedEvent(id));
        verify(fileStorageService).delete("digitized-books/abc/book.pdf");
        verify(fileStorageService).delete("digitized-books/abc/cover.png");
    }

    @Test
    void deleteDigitizedBook_withoutCover_deletesOnlyPdf() {
        UUID id = UUID.randomUUID();
        DigitizedBook book = entity();
        book.setPdfKey("digitized-books/abc/book.pdf");
        when(repository.findById(id)).thenReturn(Optional.of(book));

        service.deleteDigitizedBook(id);
        fireCommit();

        verify(fileStorageService, times(1)).delete(anyString());
        verify(fileStorageService).delete("digitized-books/abc/book.pdf");
    }

    @Test
    void deleteDigitizedBook_whenRowDeleteFails_keepsFiles() {
        UUID id = UUID.randomUUID();
        DigitizedBook book = entity();
        book.setPdfKey("digitized-books/abc/book.pdf");
        when(repository.findById(id)).thenReturn(Optional.of(book));
        doThrow(new RuntimeException("db down")).when(repository).deleteById(id);

        assertThatExceptionOfType(RuntimeException.class).isThrownBy(() -> service.deleteDigitizedBook(id));
        fireSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK);

        verifyNoInteractions(fileStorageService);
    }

    @Test
    void deleteDigitizedBook_throwsOnUnknownBook() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertThatExceptionOfType(DataNotFoundException.class).isThrownBy(() -> service.deleteDigitizedBook(id));

        verify(repository, never()).delete(any(DigitizedBook.class));
        verify(repository, never()).deleteById(any());
        verifyNoInteractions(fileStorageService);
    }

    @Test
    void exists_delegatesToRepository() {
        UUID id = UUID.randomUUID();
        when(repository.existsById(id)).thenReturn(true);

        assertThat(service.exists(id)).isTrue();
        verify(repository).existsById(id);
    }


    @Test
    void addDigitizedBook_rollbackCleanupFailure_isLoggedAndOtherFilesStillDeleted() {
        DigitizedBookRequest request = request();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenReturn(new CoverImage(new byte[]{1, 2, 3}, "image/png"));
        when(repository.save(any(DigitizedBook.class))).thenThrow(new RuntimeException("db down"));
        assertThatExceptionOfType(RuntimeException.class)
                .isThrownBy(() -> service.addDigitizedBook(request, request.physicalBookId(), pdfFile(), cover));
        ArgumentCaptor<String> uploadedKeys = ArgumentCaptor.forClass(String.class);
        verify(fileStorageService, times(2)).store(uploadedKeys.capture(), any(), anyLong(), anyString());
        String failingKey = uploadedKeys.getAllValues().getFirst();
        doThrow(new RuntimeException("s3 down")).when(fileStorageService).delete(failingKey);

        try (LogCapture logs = LogCapture.of(DigitizedBookServiceImpl.class)) {
            assertThatCode(() -> fireSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK))
                    .doesNotThrowAnyException();

            assertThat(logs.messages(Level.WARN))
                    .isEqualTo(List.of("Could not clean up orphaned S3 object " + failingKey));
            assertThat(logs.events(Level.WARN).getFirst().getThrowableProxy().getMessage()).isEqualTo("s3 down");
        }
        verify(fileStorageService).delete(uploadedKeys.getAllValues().get(1));
    }

    @Test
    void deleteDigitizedBook_afterCommitCleanupFailure_isLoggedAndCoverStillDeleted() {
        UUID id = UUID.randomUUID();
        DigitizedBook book = entity();
        book.setPdfKey("digitized-books/abc/book.pdf");
        book.setCoverKey("digitized-books/abc/cover.png");
        when(repository.findById(id)).thenReturn(Optional.of(book));
        doThrow(new RuntimeException("s3 down")).when(fileStorageService).delete("digitized-books/abc/book.pdf");

        service.deleteDigitizedBook(id);
        try (LogCapture logs = LogCapture.of(DigitizedBookServiceImpl.class)) {
            assertThatCode(this::fireCommit).doesNotThrowAnyException();

            assertThat(logs.messages(Level.WARN))
                    .isEqualTo(List.of("Could not clean up orphaned S3 object digitized-books/abc/book.pdf"));
        }
        verify(fileStorageService).delete("digitized-books/abc/cover.png");
    }

    @Test
    void cleanupOrphanedFiles_deleteFailure_isLoggedAndCountedAndOthersStillDeleted() {
        Instant old = Instant.now().minus(Duration.ofDays(2));
        when(fileStorageService.list("digitized-books/")).thenReturn(List.of(
                new StoredObject("digitized-books/a/book.pdf", old),
                new StoredObject("digitized-books/b/book.pdf", old)));
        doThrow(new RuntimeException("s3 down")).when(fileStorageService).delete("digitized-books/a/book.pdf");

        try (LogCapture logs = LogCapture.of(DigitizedBookServiceImpl.class)) {
            service.cleanupOrphanedFiles(Duration.ofHours(1));

            assertThat(logs.messages(Level.WARN))
                    .isEqualTo(List.of("Could not delete orphaned S3 object digitized-books/a/book.pdf"));
            assertThat(logs.messages(Level.INFO).contains(
                    "Storage orphan cleanup finished: found 2, deleted 1, failed 1"))
                    .isTrue();
        }
        verify(fileStorageService).delete("digitized-books/b/book.pdf");
    }

    private DigitizedBookRequest modernBookFrom(Year year) {
        return new DigitizedBookRequest("King Arthur in Cornwall", List.of("Dickinson W. Howship"),
                "The book explores the existence and life of King Arthur", "Історична",
                year, "eng", "Книга", false, null);
    }

    @Test
    void addDigitizedBook_modernBookBefore1830_isRejectedBeforeUpload() {
        assertThatExceptionOfType(IllegalResourceTypeException.class)
                .isThrownBy(() -> service.addDigitizedBook(modernBookFrom(Year.of(1011)), UUID.randomUUID(),
                        pdfFile(), null));

        verify(fileStorageService, never()).store(any(), any(), anyLong(), any());
        verify(repository, never()).save(any());
    }

    @Test
    void updateDigitizedBook_yearChangedSoTypeNoLongerFits_isRejected() {
        DigitizedBook book = entity();
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));

        assertThatExceptionOfType(IllegalResourceTypeException.class)
                .isThrownBy(() -> service.updateDigitizedBook(book.getId(), modernBookFrom(Year.of(1011))));

        verify(repository, never()).save(any());
        assertThat(book.getPublishingYear()).isEqualTo(Year.of(1820));
    }

    private DigitizedBook bookWithCover() {
        DigitizedBook book = entity();
        book.setPdfKey("digitized-books/abc/book.pdf");
        book.setCoverKey("digitized-books/abc/cover.jpg");
        book.setCoverContentType("image/jpeg");
        when(repository.findById(book.getId())).thenReturn(Optional.of(book));
        return book;
    }

    @Test
    void updateCover_storesNewCoverAndDeletesOldOneAfterCommit() {
        DigitizedBook book = bookWithCover();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenReturn(new CoverImage(new byte[]{1, 2, 3}, "image/png"));
        when(repository.save(any(DigitizedBook.class))).thenAnswer(inv -> inv.getArgument(0));
        String oldUrl = service.getDigitizedBook(book.getId(), null).coverUrl();

        DigitizedBookResponse response = service.updateCover(book.getId(), cover);

        assertThat(book.getCoverKey()).startsWith("digitized-books/abc/cover-").endsWith(".png");
        assertThat(book.getCoverContentType()).isEqualTo("image/png");
        assertThat(response.coverUrl()).startsWith("/api/v1/digitized-books/" + book.getId() + "/cover?v=")
                .isNotEqualTo(oldUrl);
        verify(fileStorageService).store(eq(book.getCoverKey()), any(), anyLong(), eq("image/png"));
        verify(fileStorageService, never()).delete(anyString());

        fireCommit();
        verify(fileStorageService).delete("digitized-books/abc/cover.jpg");
        verify(fileStorageService, never()).delete(book.getCoverKey());
    }

    @Test
    void updateCover_whenSaveFails_keepsOldCoverAndRemovesNewUpload() {
        DigitizedBook book = bookWithCover();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenReturn(new CoverImage(new byte[]{1, 2, 3}, "image/png"));
        when(repository.save(any(DigitizedBook.class))).thenThrow(new RuntimeException("db down"));
        ArgumentCaptor<String> uploaded = ArgumentCaptor.forClass(String.class);

        assertThatExceptionOfType(RuntimeException.class).isThrownBy(() -> service.updateCover(book.getId(), cover));
        fireSynchronizations(TransactionSynchronization.STATUS_ROLLED_BACK);

        verify(fileStorageService).store(uploaded.capture(), any(), anyLong(), any());
        verify(fileStorageService).delete(uploaded.getValue());
        verify(fileStorageService, never()).delete("digitized-books/abc/cover.jpg");
    }

    @Test
    void updateCover_invalidImage_changesNothing() {
        DigitizedBook book = bookWithCover();
        MockMultipartFile cover = coverFile();
        when(fileValidator.prepareCover(cover)).thenThrow(new InvalidUploadException("Image is not valid"));

        assertThatExceptionOfType(InvalidUploadException.class).isThrownBy(() -> service.updateCover(book.getId(), cover));

        verifyNoInteractions(fileStorageService);
        verify(repository, never()).save(any());
        assertThat(book.getCoverKey()).isEqualTo("digitized-books/abc/cover.jpg");
    }
}
