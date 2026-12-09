package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;
import ua.fictionallibrary.digital_lib.starter.exception.DuplicateException;
import ua.fictionallibrary.digital_lib.user.*;
import ua.fictionallibrary.digital_lib.user.implementation.LibraryCardServiceImpl;
import ua.fictionallibrary.digital_lib.user.dto.LibraryCardRequest;
import ua.fictionallibrary.digital_lib.user.implementation.UserServiceImpl;

import java.time.Year;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LibraryCardServiceImplTest {

    @Mock
    private LibraryCardRepository libraryCardRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    ApplicationEventPublisher eventPublisher;
    @Mock
    PasswordEncoder passwordEncoder;
    @Mock
    UserService userService;

    private LibraryCardService libraryCardService;

    @BeforeEach
    void setup() {
        userService = new UserServiceImpl(userRepository, eventPublisher, passwordEncoder);
        libraryCardService = new LibraryCardServiceImpl(libraryCardRepository, userRepository, eventPublisher);
    }

    private LibraryCardRequest request() {
        return new LibraryCardRequest(
                "wwww@wwww.com",
                "04210",
                Year.of(2006),
                "Hahahahahaha",
                "AAAAA",
                "Meme org",
                "Senior idiot"
        );
    }

    @Test
    void addLibraryCard_existingUser_savesCard() {
        final var userId = UUID.randomUUID();
        final var user = mock(User.class);
        final var libraryCard = new LibraryCard(user, "wwww@wwww.com", "04210", Year.of(2006), "Hahahahahaha");
        libraryCard.setOwnerId(userId);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(libraryCardRepository.existsByOwnerId(userId)).thenReturn(false);
        when(libraryCardRepository.save(any(LibraryCard.class))).thenReturn(libraryCard);


        final var response = libraryCardService.addLibraryCard(userId, request());
        assertThat(response).isNotNull();
        assertThat(response.ownerId()).isEqualTo(userId);
        assertThat(response.email()).isEqualTo("wwww@wwww.com");

        verify(libraryCardRepository).save(any(LibraryCard.class));
        verify(eventPublisher).publishEvent(any(LibraryCardAddedEvent.class));
    }

    @Test
    void addLibraryCard_unknownUser_throwsNotFound() {
        final var userId = UUID.randomUUID();
        when(userRepository.findById(userId)).thenReturn(Optional.empty());
        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> libraryCardService.addLibraryCard(userId, request()));

        verify(libraryCardRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(LibraryCardAddedEvent.class));
    }

    @Test
    void addLibraryCard_duplicate_throwsDuplicate() {
        final var userId = UUID.randomUUID();
        final var user = mock(User.class);
        when(userRepository.findById(userId)).thenReturn(Optional.of(user));
        when(libraryCardRepository.existsByOwnerId(userId)).thenReturn(true);
        assertThatExceptionOfType(DuplicateException.class)
                .isThrownBy(() -> libraryCardService.addLibraryCard(userId, request()));
        verify(libraryCardRepository, never()).save(any());
        verify(eventPublisher, never()).publishEvent(any(LibraryCardAddedEvent.class));
    }

    @Test
    void updateLibraryCard_unknownCard_throwsNotFound() {
        final var userId = UUID.randomUUID();
        when(libraryCardRepository.findByOwnerId(userId)).thenReturn(Optional.empty());
        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> libraryCardService.updateLibraryCard(userId, request()));
        verify(libraryCardRepository, never()).save(any());
    }

    @Test
    void deleteLibraryCard_unknownCard_throwsNotFound() {
        final var userId = UUID.randomUUID();
        when(libraryCardRepository.existsByOwnerId(userId)).thenReturn(false);
        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> libraryCardService.deleteLibraryCard(userId));
        verify(libraryCardRepository, never()).deleteById(any());
    }

    @Test
    void deleteLibraryCard_existingCard_deletesIt() {
        final var userId = UUID.randomUUID();
        when(libraryCardRepository.existsByOwnerId(userId)).thenReturn(true);
        libraryCardService.deleteLibraryCard(userId);
        verify(libraryCardRepository).deleteById(userId);
    }

    @Test
    void getLibraryCard_unknownCard_throwsNotFound() {
        final var userId = UUID.randomUUID();
        when(libraryCardRepository.findByOwnerId(userId)).thenReturn(Optional.empty());
        assertThatExceptionOfType(DataNotFoundException.class)
                .isThrownBy(() -> libraryCardService.getLibraryCard(userId));
        assertThatExceptionOfType(DataNotFoundException.class).isThrownBy(() -> libraryCardService.getEmail(userId));
    }
}
