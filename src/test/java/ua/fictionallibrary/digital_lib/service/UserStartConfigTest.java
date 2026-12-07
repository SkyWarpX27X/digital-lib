package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import ua.fictionallibrary.digital_lib.user.User;
import ua.fictionallibrary.digital_lib.user.UserRepository;
import ua.fictionallibrary.digital_lib.user.UserRole;
import ua.fictionallibrary.digital_lib.user.config.UserStartConfig;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class UserStartConfigTest {

    private final UserRepository repository = mock(UserRepository.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final UserStartConfig config = new UserStartConfig();

    private void runInitAdmin(String username, String password) throws Exception {
        CommandLineRunner runner = config.initAdmin(repository, encoder, username, password);
        runner.run();
    }

    @Test
    void initAdmin_createsActiveAdminWithEncodedPassword() throws Exception {
        when(repository.existsByUsername("root")).thenReturn(false);
        when(encoder.encode("s3cret")).thenReturn("encoded");

        runInitAdmin("root", "s3cret");

        ArgumentCaptor<User> saved = ArgumentCaptor.forClass(User.class);
        verify(repository).save(saved.capture());
        assertThat(saved.getValue().getUsername()).isEqualTo("root");
        assertThat(saved.getValue().getPassword()).isEqualTo("encoded");
        assertThat(saved.getValue().getRole()).isEqualTo(UserRole.ADMIN);
        assertThat(saved.getValue().isActive()).isTrue();
    }

    @Test
    void initAdmin_existingAdmin_isLeftUntouched() throws Exception {
        when(repository.existsByUsername("root")).thenReturn(true);

        runInitAdmin("root", "s3cret");

        verify(repository, never()).save(any());
        verifyNoInteractions(encoder);
    }

    @Test
    void initAdmin_blankUsername_failsStartup() {
        assertThatThrownBy(() -> runInitAdmin(" ", "s3cret"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_USERNAME");
        verifyNoInteractions(repository);
    }

    @Test
    void initAdmin_blankPassword_failsStartup() {
        assertThatThrownBy(() -> runInitAdmin("root", ""))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("ADMIN_PASSWORD");
        verifyNoInteractions(repository);
    }
}
