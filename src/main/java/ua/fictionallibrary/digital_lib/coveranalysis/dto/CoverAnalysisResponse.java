package ua.fictionallibrary.digital_lib.coveranalysis.dto;

import ua.fictionallibrary.digital_lib.coveranalysis.AnalysisStatus;

import java.time.Instant;
import java.util.UUID;

public record CoverAnalysisResponse(
        UUID id,
        String fileName,
        String contentType,
        AnalysisStatus status,
        BookMetadataSuggestion suggestion,
        long processingMs,
        Instant createdAt,
        UUID createdBy,
        String createdByName
) { }
