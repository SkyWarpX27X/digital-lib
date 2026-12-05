package ua.fictionallibrary.digital_lib.user;

import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import ua.fictionallibrary.digital_lib.user.dto.UserRequest;
import ua.fictionallibrary.digital_lib.user.dto.UserResponse;

import java.util.Map;
import java.util.Set;
import java.util.UUID;

public interface UserService {

    UserResponse getUser(UUID userId);
    Page<UserResponse> getAllUsers(@Nullable UserRole role, @Nullable String q, Pageable pageable);
    UserResponse addUser(UserRequest request, boolean byAdmin);
    UserResponse updateUser(UUID userId, UserRequest request, UUID actorId, boolean byAdmin);
    UserResponse updateRoleAndStatus(UUID userId, UserRole role, Boolean isActive, UUID actorId);
    void deleteUser(UUID userId);
    boolean existsById(UUID userId);
    boolean existsByLogin(String login);
    Map<UUID, String> getUsernames(Set<UUID> userIds);
}
