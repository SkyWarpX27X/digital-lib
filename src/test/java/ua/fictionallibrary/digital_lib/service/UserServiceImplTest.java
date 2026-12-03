package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.user.User;
import ua.fictionallibrary.digital_lib.user.UserRepository;
import ua.fictionallibrary.digital_lib.user.UserService;
import ua.fictionallibrary.digital_lib.user.implementation.UserServiceImpl;
import ua.fictionallibrary.digital_lib.user.UserRole;
import ua.fictionallibrary.digital_lib.user.dto.UserRequest;

import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class UserServiceImplTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    PasswordEncoder passwordEncoder;

    private UserService service;

    @BeforeEach
    public void setup() {
        service = new UserServiceImpl(userRepository, eventPublisher, passwordEncoder);
    }

    private static UserRequest request(UserRole role, boolean isActive) {
        return new UserRequest("wwnothasmile", "09254a@!_m~~", "Illia", "Illienko", "Illiovych", role, isActive);
    }

    private User savedUser() {
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        return captor.getValue();
    }

    @Test
    void successfullyAddedUser() {
        final var userRequest = request(UserRole.READER, true);
        when(passwordEncoder.encode(userRequest.password())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        final var response = service.addUser(userRequest, false);

        User user = savedUser();
        assertNotNull(response);
        assertEquals(userRequest.name(), response.name());
        assertEquals(userRequest.surname(), response.surname());
        assertEquals(userRequest.patronymic(), response.patronymic());
        assertEquals(UserRole.READER, response.role());
        assertEquals("encoded", user.getPassword());
    }

    @Test
    void addUser_byNonAdmin_isAlwaysActiveReader() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.addUser(request(UserRole.ADMIN, false), false);

        User user = savedUser();
        assertEquals(UserRole.READER, user.getRole());
        assertTrue(user.isActive());
    }

    @Test
    void addUser_byAdmin_keepsRequestedRoleAndStatus() {
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.addUser(request(UserRole.BOOK_DELIVERY_DEPARTMENT, false), true);

        User user = savedUser();
        assertEquals(UserRole.BOOK_DELIVERY_DEPARTMENT, user.getRole());
        assertFalse(user.isActive());
    }

    @Test
    void updateUser_byNonAdmin_keepsRoleAndStatus() {
        UUID id = UUID.randomUUID();
        User existing = new User("wwnothasmile", "old", "Illia", "Illienko", "Illiovych", UserRole.READER, true);
        when(userRepository.findById(id)).thenReturn(Optional.of(existing));
        when(passwordEncoder.encode(anyString())).thenReturn("encoded");
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        service.updateUser(id, request(UserRole.ADMIN, false), id, false);

        User user = savedUser();
        assertEquals(UserRole.READER, user.getRole());
        assertTrue(user.isActive());
    }

    @Test
    void userRequest_toString_hidesPassword() {
        assertFalse(request(UserRole.READER, true).toString().contains("09254a@!_m~~"));
    }

    @Test
    void updatingNonExistentUserThrows() {
        UUID id = UUID.randomUUID();
        when(userRepository.findById(id)).thenReturn(Optional.empty());

        assertThrows(DataNotFoundException.class,
                () -> service.updateUser(id, request(UserRole.READER, true), UUID.randomUUID(), true));
    }

    @Test
    void deletingNonExistentThrows() {
        final var uuid = UUID.randomUUID();
        when(userRepository.existsById(uuid)).thenReturn(false);

        assertThrows(DataNotFoundException.class, () -> service.deleteUser(uuid));
    }
}
