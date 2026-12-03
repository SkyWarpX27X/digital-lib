package ua.fictionallibrary.digital_lib.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.jspecify.annotations.NonNull;
import ua.fictionallibrary.digital_lib.user.UserRole;


public record UserRequest(
        @NotBlank(message = "Username must not be empty")
        String username,

        @NotBlank(message = "Password must not be empty")
        String password,

        @NotBlank(message = "Name must not be empty")
        String name,

        @NotBlank(message = "Surname must not be empty")
        String surname,

        String patronymic,

        @NotNull(message = "User role must not be empty")
        UserRole role,

        boolean isActive
) {
    @Override
    public @NonNull String toString() {
        return "UserRequest[username=" + username + ", password=***, name=" + name + ", surname=" + surname
                + ", patronymic=" + patronymic + ", role=" + role + ", isActive=" + isActive + "]";
    }
}
