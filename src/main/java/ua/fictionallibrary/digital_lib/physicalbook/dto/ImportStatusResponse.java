package ua.fictionallibrary.digital_lib.physicalbook.dto;

import java.time.LocalDateTime;

public record ImportStatusResponse(
        String status,
        long readCount,
        long writeCount,
        long duplicateCount,
        long skipCount,
        LocalDateTime startTime,
        LocalDateTime endTime
) {
}
