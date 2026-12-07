package ua.fictionallibrary.digital_lib.digitizedbook.dto;

import java.time.LocalDateTime;

public record ExportStatusResponse(String status, long writeCount, LocalDateTime startTime, LocalDateTime endTime) {
}
