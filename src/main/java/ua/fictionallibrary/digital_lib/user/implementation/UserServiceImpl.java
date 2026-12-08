package ua.fictionallibrary.digital_lib.user.implementation;

import org.springframework.context.ApplicationEventPublisher;
import org.jspecify.annotations.Nullable;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import ua.fictionallibrary.digital_lib.common.PageRequests;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.exception.SelfDeactivationException;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;
import ua.fictionallibrary.digital_lib.user.*;
import ua.fictionallibrary.digital_lib.user.dto.UserRequest;
import ua.fictionallibrary.digital_lib.user.dto.UserResponse;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserServiceImpl implements UserService {
    private static final String SURNAME = "surname";

    private final UserRepository userRepository;
    private final ApplicationEventPublisher eventPublisher;
    private final PasswordEncoder passwordEncoder;

    public UserServiceImpl(UserRepository userRepository, ApplicationEventPublisher eventPublisher, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.eventPublisher = eventPublisher;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional(readOnly = true)
    public UserResponse getUser(UUID userId) {
        return userRepository.findById(userId)
                .map(this::toResponse)
                .orElseThrow(() -> new DataNotFoundException("User " + userId + " not found"));
    }

    @Override
    @Transactional(readOnly = true)
    public Page<UserResponse> getAllUsers(@Nullable UserRole role, @Nullable String q, Pageable pageable) {
        Pageable sorted = PageRequests.sorted(pageable, Sort.by(SURNAME, "name"),
                Map.of(SURNAME, SURNAME, "username", "username"));
        return userRepository.search(role, (q == null || q.isBlank()) ? null : q.trim(), sorted).map(this::toResponse);
    }

    @Override
    @Transactional
    @AuditAction
    public UserResponse addUser(UserRequest request, boolean byAdmin) {
        User user = toEntity(request);
        if (!byAdmin) {
            user.setRole(UserRole.READER);
            user.setActive(true);
        }
        if (userRepository.existsByUsername(user.getUsername()))
            throw new DuplicateException("User with username " + user.getUsername() + " already exists");
        user.setPassword(passwordEncoder.encode(user.getPassword()));
        User saved = userRepository.save(user);
        eventPublisher.publishEvent(new UserAddedEvent(
                saved.toString()
        ));
        return toResponse(saved);
    }

    @Override
    @Transactional
    @AuditAction
    public UserResponse updateUser(UUID userId, UserRequest request, UUID actorId, boolean byAdmin) {
        User user = toEntity(request);
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new DataNotFoundException("Can't update non-existent user " + userId));
        if (!existing.getUsername().equals(user.getUsername()) && userRepository.existsByUsername(user.getUsername()))
            throw new DuplicateException("User with username " + user.getUsername() + " already exists");
        existing.setUsername(user.getUsername());
        existing.setPassword(passwordEncoder.encode(user.getPassword()));
        existing.setName(user.getName());
        existing.setSurname(user.getSurname());
        existing.setPatronymic(user.getPatronymic());
        if (byAdmin) {
            requireNotSelfDeactivation(userId, user.isActive(), actorId);
            existing.setRole(user.getRole());
            existing.setActive(user.isActive());
        }
        return toResponse(userRepository.save(existing));
    }

    @Override
    @Transactional
    @AuditAction
    public UserResponse updateRoleAndStatus(UUID userId, UserRole role, Boolean isActive, UUID actorId) {
        User existing = userRepository.findById(userId)
                .orElseThrow(() -> new DataNotFoundException("Can't update non-existent user " + userId));
        if (isActive != null) {
            requireNotSelfDeactivation(userId, isActive, actorId);
            existing.setActive(isActive);
        }
        if (role != null) existing.setRole(role);
        return toResponse(userRepository.save(existing));
    }

    private static void requireNotSelfDeactivation(UUID userId, boolean isActive, UUID actorId) {
        if (!isActive && userId.equals(actorId))
            throw new SelfDeactivationException("Адміністратор не може деактивувати власний обліковий запис");
    }

    @Override
    @Transactional
    @AuditAction
    public void deleteUser(UUID userId) {
        if (!userRepository.existsById(userId))
            throw new DataNotFoundException("Can't delete non-existent user " + userId);
        userRepository.deleteById(userId);
    }

    @Override
    public boolean existsById(UUID userId) {
        return userRepository.existsById(userId);
    }

    @Override
    public boolean existsByLogin(String login) {
        return userRepository.existsByUsername(login);
    }

    @Override
    public Map<UUID, String> getUsernames(Set<UUID> ids) {
        if (ids.isEmpty())
            return Map.of();
        return userRepository.findByIdIn(ids).stream().collect(Collectors.toMap(UsernameView::getId, UsernameView::getUsername));
    }

    private static User toEntity(UserRequest request) {
        return new User(request.username(), request.password(), request.name(), request.surname(),
                request.patronymic(), request.role(), request.isActive());
    }

    private UserResponse toResponse(User entity) {
        return new UserResponse(entity.getId(), entity.getUsername(), entity.getName(), entity.getSurname(), entity.getPatronymic(), entity.getRole(), entity.isActive());
    }
}
