package ua.fictionallibrary.digital_lib.user.dto;

import org.jspecify.annotations.NonNull;
import com.fasterxml.jackson.annotation.JsonFormat;

import java.time.Year;
import java.util.UUID;

public record LibraryCardResponse(
        UUID ownerId,
        String email,
        String postcode,
        @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy")
        Year birthYear,
        String livingAddress,
        String workOrStudyAddress,
        String organisation,
        String workPosition
) {
    // Personal data is masked: toString() ends up in audit_log and in logs.
    @Override
    public @NonNull String toString() {
        return "LibraryCardResponse[ownerId=" + ownerId + ", email=***, postcode=***, birthYear=***, "
                + "livingAddress=***, workOrStudyAddress=***, organisation=***, workPosition=***]";
    }
}
