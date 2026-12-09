package ua.fictionallibrary.digital_lib.user.dto;

import org.jspecify.annotations.NonNull;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.util.UUID;

public record UserResponse (
    UUID id,
    String username,
    String name,
    String surname,
    String patronymic,
    UserRole role,
    boolean isActive
) {
    @Override
    public @NonNull String toString() {
        return "UserResponse[id=" + id + ", username=" + username + ", name=***, surname=***, patronymic=***, role="
                + role + ", isActive=" + isActive + "]";
    }
}
