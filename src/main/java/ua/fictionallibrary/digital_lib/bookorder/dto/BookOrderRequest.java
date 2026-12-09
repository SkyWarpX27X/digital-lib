package ua.fictionallibrary.digital_lib.bookorder.dto;

import org.jspecify.annotations.NonNull;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import ua.fictionallibrary.digital_lib.common.OnCreate;

import java.util.UUID;

public record BookOrderRequest(
        String emailForDelivery,
        @NotNull(message = "Book must be specified")
        UUID book,
        @AssertTrue(groups = OnCreate.class, message = "Order cannot be created already finished")
        boolean isOpen
) {
    // Personal data is masked: toString() ends up in audit_log and in logs.
    @Override
    public @NonNull String toString() {
        return "BookOrderRequest[emailForDelivery=***, book=" + book + ", isOpen=" + isOpen + "]";
    }
}
