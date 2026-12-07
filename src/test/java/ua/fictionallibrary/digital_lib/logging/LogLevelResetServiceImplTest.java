package ua.fictionallibrary.digital_lib.logging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.logging.LogLevel;
import org.springframework.boot.logging.LoggerConfiguration;
import org.springframework.boot.logging.LoggingSystem;
import ua.fictionallibrary.digital_lib.logging.implementations.LogLevelResetServiceImpl;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

class LogLevelResetServiceImplTest {

    private static final Duration RESET_AFTER = Duration.ofMinutes(30);
    private static final Instant T0 = Instant.parse("2026-01-01T10:00:00Z");
    private static final String APP = "ua.fictionallibrary";

    private final LoggingSystem loggingSystem = mock(LoggingSystem.class);
    private final List<LoggerConfiguration> configs = new ArrayList<>();
    private final LogLevelResetServiceImpl service = new LogLevelResetServiceImpl(loggingSystem, RESET_AFTER);

    @BeforeEach
    void setUp() {
        when(loggingSystem.getLoggerConfigurations()).thenAnswer(_ -> List.copyOf(configs));
    }

    private void configure(String name, LogLevel level) {
        configs.removeIf(c -> c.getName().equals(name));
        configs.add(new LoggerConfiguration(name, level, level == null ? LogLevel.INFO : level));
    }

    @Test
    void raisedLevel_isResetToBaseAfterTimeout() {
        configure(APP, LogLevel.INFO);
        service.rememberBaseLevels();

        configure(APP, LogLevel.DEBUG);
        service.check(T0);
        service.check(T0.plus(RESET_AFTER));
        verify(loggingSystem, never()).setLogLevel(anyString(), any());

        service.check(T0.plus(RESET_AFTER).plusSeconds(1));
        verify(loggingSystem).setLogLevel(APP, LogLevel.INFO);
    }

    @Test
    void loggerWithoutBaseLevel_isResetToInherited() {
        service.rememberBaseLevels();

        configure("org.hibernate.SQL", LogLevel.TRACE);
        service.check(T0);
        service.check(T0.plus(RESET_AFTER).plusSeconds(1));

        verify(loggingSystem).setLogLevel("org.hibernate.SQL", null);
    }

    @Test
    void levelThatIsTheConfiguredBase_isNeverReset() {
        configure(APP, LogLevel.DEBUG);
        service.rememberBaseLevels();

        service.check(T0);
        service.check(T0.plus(RESET_AFTER).plusSeconds(1));

        verify(loggingSystem, never()).setLogLevel(anyString(), any());
    }

    @Test
    void nonDiagnosticLevels_areIgnored() {
        service.rememberBaseLevels();

        configure(APP, LogLevel.WARN);
        configure("other", null);
        service.check(T0);
        service.check(T0.plus(RESET_AFTER).plusSeconds(1));

        verify(loggingSystem, never()).setLogLevel(anyString(), any());
    }

    @Test
    void loweredManually_thenRaisedAgain_restartsTheTimer() {
        configure(APP, LogLevel.INFO);
        service.rememberBaseLevels();

        configure(APP, LogLevel.DEBUG);
        service.check(T0);
        configure(APP, LogLevel.INFO);
        service.check(T0.plus(Duration.ofMinutes(20)));
        configure(APP, LogLevel.DEBUG);
        service.check(T0.plus(Duration.ofMinutes(25)));

        service.check(T0.plus(RESET_AFTER).plusSeconds(1));
        verify(loggingSystem, never()).setLogLevel(anyString(), any());

        service.check(T0.plus(Duration.ofMinutes(25)).plus(RESET_AFTER).plusSeconds(1));
        verify(loggingSystem).setLogLevel(APP, LogLevel.INFO);
    }
}
