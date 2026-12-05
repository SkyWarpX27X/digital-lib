package ua.fictionallibrary.digital_lib.coveranalysis.implementations;

import jakarta.annotation.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.MimeType;
import org.springframework.util.MimeTypeUtils;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.coveranalysis.AnalysisStatus;
import ua.fictionallibrary.digital_lib.coveranalysis.CoverAnalysis;
import ua.fictionallibrary.digital_lib.coveranalysis.CoverAnalysisRepository;
import ua.fictionallibrary.digital_lib.coveranalysis.CoverAnalysisService;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.BookMetadataSuggestion;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;
import ua.fictionallibrary.digital_lib.filestorage.FileValidator;
import ua.fictionallibrary.digital_lib.user.UserService;

import java.time.Duration;
import java.time.Instant;
import java.time.Year;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class CoverAnalysisServiceImpl implements CoverAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(CoverAnalysisServiceImpl.class);

    private final CoverAnalysisRepository coverAnalysisRepository;
    private final FileValidator fileValidator;
    private final UserService userService;
    private final ChatClient coverAnalysisChatClient;

    public CoverAnalysisServiceImpl(CoverAnalysisRepository coverAnalysisRepository, FileValidator fileValidator,
                                    UserService userService, ChatClient coverAnalysisChatClient) {
        this.coverAnalysisRepository = coverAnalysisRepository;
        this.fileValidator = fileValidator;
        this.userService = userService;
        this.coverAnalysisChatClient = coverAnalysisChatClient;
    }

    @Override
    @Transactional
    public CoverAnalysisResponse analyze(MultipartFile file, UUID userId) {
        fileValidator.validateCoverImage(file);
        String contentType = file.getContentType();
        MimeType mimeType = (contentType != null) ? MimeTypeUtils.parseMimeType(contentType) : MimeTypeUtils.APPLICATION_OCTET_STREAM;
        Instant createdAt = Instant.now();

        BookMetadataSuggestion metadataSuggestion;
        String modelErrorMessage = null;
        try {
            metadataSuggestion = coverAnalysisChatClient.prompt()
                    .user(userSpec -> userSpec
                            .text("Зробіть здогадку метаданих обкладинки за наданим файлом.")
                            .media(mimeType, file.getResource()))
                    .call()
                    .entity(BookMetadataSuggestion.class);
            if (metadataSuggestion == null)
                modelErrorMessage = "Model returned no response.";
        }
        // Deliberately broad: exceptions may come from unrelated hierarchies (Spring AI, genai SDK, I/O, JSON mapping)
        catch (Exception ex) {
            log.warn("Cover analysis of '{}' failed: {}", file.getOriginalFilename(), ex.toString());
            metadataSuggestion = null;
            modelErrorMessage = ex.getMessage();
        }

        long processingMs = Duration.between(createdAt, Instant.now()).toMillis();
        CoverAnalysis analysis;
        BookMetadataSuggestion suggestionForResponse;
        if (metadataSuggestion != null) {
            analysis = successAnalysis(file.getOriginalFilename(), contentType, metadataSuggestion, processingMs,
                    createdAt, userId);
            suggestionForResponse = metadataSuggestion;
        }
        else {
            BookMetadataSuggestion empty = BookMetadataSuggestion.empty();
            analysis = fallbackAnalysis(file.getOriginalFilename(), contentType, modelErrorMessage, processingMs, createdAt,
                    userId);
            suggestionForResponse = empty;
        }

        coverAnalysisRepository.save(analysis);
        return toResponse(analysis, suggestionForResponse);
    }

    @Transactional(readOnly = true)
    @Override
    public Page<CoverAnalysisResponse> findHistory(@Nullable AnalysisStatus status, Pageable pageable) {
        Page<CoverAnalysis> page = (status != null) ? coverAnalysisRepository.findByStatus(status, pageable)
                : coverAnalysisRepository.findAll(pageable);

        Set<UUID> creatorIds = page.getContent().stream()
                .map(CoverAnalysis::getCreatedBy)
                .collect(Collectors.toSet());
        Map<UUID, String> usernamesById = userService.getUsernames(creatorIds);

        return page.map(analysis -> toResponse(analysis, toSuggestion(analysis), usernamesById));
    }

    private CoverAnalysisResponse toResponse(CoverAnalysis analysis, BookMetadataSuggestion suggestion) {
        return toResponse(analysis, suggestion, Map.of(analysis.getCreatedBy(),
                userService.getUser(analysis.getCreatedBy()).username()));
    }

    private CoverAnalysisResponse toResponse(CoverAnalysis analysis, BookMetadataSuggestion suggestion,
                                             Map<UUID, String> usernamesById) {
        String createdByName = usernamesById.get(analysis.getCreatedBy());
        return new CoverAnalysisResponse(analysis.getId(), analysis.getFileName(), analysis.getContentType(),
                analysis.getStatus(), suggestion, analysis.getProcessingMs(), analysis.getCreatedAt(),
                analysis.getCreatedBy(), createdByName);
    }


    private BookMetadataSuggestion toSuggestion(CoverAnalysis analysis) {
        return new BookMetadataSuggestion(analysis.getSuggestedName(), analysis.getSuggestedAuthors(),
                analysis.getSuggestedTopic(), analysis.getPublishingYear() != null ?
                analysis.getPublishingYear().getValue() : null, analysis.getSuggestedLanguage(),
                analysis.getSuggestedResourceType(), analysis.getConfidence(), analysis.getNotes());
    }

    private CoverAnalysis successAnalysis(String fileName, String contentType, BookMetadataSuggestion s,
                                          Long processingMs, Instant createdAt, UUID userId) {
        Year publishingYear = (s.publishingYear() != null) ? Year.of(s.publishingYear()) : null;
        return new CoverAnalysis(fileName, contentType, s.name(), s.authors(), s.topic(), publishingYear,
                s.language(), s.resourceType(), s.confidence(), s.notes(), AnalysisStatus.SUCCESS, null,
                processingMs, createdAt, userId);
    }

    private CoverAnalysis fallbackAnalysis(String fileName, String contentType, String errorMessage, Long processingMs,
                                           Instant createdAt, UUID userId) {
        return new CoverAnalysis(fileName, contentType, null, null, null,
                null, null, null, 0.0,
                "Не вдалося згенерувати припущення.", AnalysisStatus.FALLBACK, errorMessage, processingMs,
                createdAt, userId);
    }
}
