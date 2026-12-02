package ua.fictionallibrary.digital_lib.coveranalysis;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.coveranalysis.dto.CoverAnalysisResponse;

import java.util.UUID;

/**
 * Shared contract.
 * <p>
 * Each analysis is stored in table {@code cover_analyses} with columns
 * {@code id, file_name, content_type, result, status, error_message, processing_ms, created_at, created_by}.
 * {@code error_message} is stored only, never returned to clients.
 * <p>
 * Inject {@code ChatClient.Builder} / {@code ChatModel}, not a concrete Gemini model class,
 * so tests can substitute the model.
 */
public interface CoverAnalysisService {

    /**
     * Validates the file first (JPEG / PNG / WebP by signature, at most {@code app.analysis.max-file-size}),
     * before calling the model and before persisting anything.
     *
     * @return {@code SUCCESS} with the model's suggestion, or {@code FALLBACK} with
     *         {@code BookMetadataSuggestion.empty()} on any model error; never throws because of the model.
     *         The analysis is persisted in both cases.
     * @throws ua.fictionallibrary.digital_lib.exception.InvalidUploadException if the file is empty, not a supported
     *         image or too large (mapped to 400); nothing is persisted then
     */
    CoverAnalysisResponse analyze(MultipartFile file, UUID userId);

    /** @param pageable sorting is supplied by the controller */
    Page<CoverAnalysisResponse> findHistory(@Nullable AnalysisStatus status, Pageable pageable);
}
