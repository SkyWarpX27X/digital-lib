package ua.fictionallibrary.digital_lib.bookorder.dto;

import org.jspecify.annotations.NonNull;
import java.time.Instant;
import java.util.UUID;

public record BookOrderResponse(
        UUID id,
        UUID creatorId,
        String creatorName,
        String emailForDelivery,
        UUID book,
        String bookName,
        String bookAuthors,
        boolean isOpen,
        Instant createdAt
) {
    // Personal data is masked: toString() ends up in audit_log and in logs.
    @Override
    public @NonNull String toString() {
        return "BookOrderResponse[id=" + id + ", creatorId=" + creatorId + ", creatorName=***, emailForDelivery=***, book="
                + book + ", bookName=" + bookName + ", bookAuthors=" + bookAuthors + ", isOpen=" + isOpen
                + ", createdAt=" + createdAt + "]";
    }
}
