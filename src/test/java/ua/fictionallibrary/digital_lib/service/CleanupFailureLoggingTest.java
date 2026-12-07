package ua.fictionallibrary.digital_lib.service;

import ch.qos.logback.classic.Level;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.Signature;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.audit.AuditAspect;
import ua.fictionallibrary.digital_lib.audit.AuditLogService;
import ua.fictionallibrary.digital_lib.digitizedbook.implementations.DigitizedBookExportJobConfig;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.filestorage.StoredObject;
import ua.fictionallibrary.digital_lib.support.LogCapture;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class CleanupFailureLoggingTest {

    @Test
    void oldExports_deletesOnlyThoseOlderThanRetention_andLogsFailures() {
        FileStorageService storage = mock(FileStorageService.class);
        Instant old = Instant.now().minus(Duration.ofDays(8));
        when(storage.list("exports/")).thenReturn(List.of(
                new StoredObject("exports/1.csv", old),
                new StoredObject("exports/2.csv", old),
                new StoredObject("exports/3.csv", Instant.now().minus(Duration.ofDays(1)))));
        doThrow(new RuntimeException("s3 down")).when(storage).delete("exports/1.csv");

        try (LogCapture logs = LogCapture.of(DigitizedBookExportJobConfig.class)) {
            ReflectionTestUtils.invokeMethod(DigitizedBookExportJobConfig.class, "deleteOldExports", storage);

            assertThat(logs.messages(Level.WARN)).containsExactly("Failed to delete old export exports/1.csv");
        }
        verify(storage).delete("exports/2.csv");
        verify(storage, never()).delete("exports/3.csv");
    }

    @Test
    void auditWriteFailure_isLogged_andOriginalResultIsReturned() throws Throwable {
        AuditLogService auditLogService = mock(AuditLogService.class);
        doThrow(new RuntimeException("db down")).when(auditLogService).save(any());
        ProceedingJoinPoint pjp = joinPoint();
        when(pjp.proceed()).thenReturn("result");

        try (LogCapture logs = LogCapture.of(AuditAspect.class)) {
            Object result = new AuditAspect(auditLogService).audit(pjp, auditAction());

            assertThat(result).isEqualTo("result");
            assertThat(logs.messages(Level.ERROR)).containsExactly("Failed to write audit log for Service.method()");
            assertThat(logs.events(Level.ERROR).getFirst().getThrowableProxy().getMessage()).isEqualTo("db down");
        }
    }

    @Test
    void auditWriteFailure_doesNotHideTheOriginalException() throws Throwable {
        AuditLogService auditLogService = mock(AuditLogService.class);
        doThrow(new RuntimeException("db down")).when(auditLogService).save(any());
        ProceedingJoinPoint pjp = joinPoint();
        IllegalStateException original = new IllegalStateException("business failure");
        when(pjp.proceed()).thenThrow(original);

        try (LogCapture logs = LogCapture.of(AuditAspect.class)) {
            AuditAspect aspect = new AuditAspect(auditLogService);
            AuditAction action = auditAction();

            assertThat(assertThrows(IllegalStateException.class,
                    () -> aspect.audit(pjp, action))).isSameAs(original);
            assertThat(logs.messages(Level.ERROR)).hasSize(1);
        }
    }

    private static ProceedingJoinPoint joinPoint() {
        ProceedingJoinPoint pjp = mock(ProceedingJoinPoint.class);
        Signature signature = mock(Signature.class);
        when(signature.toShortString()).thenReturn("Service.method()");
        when(pjp.getSignature()).thenReturn(signature);
        when(pjp.getArgs()).thenReturn(new Object[]{"arg"});
        return pjp;
    }

    private static AuditAction auditAction() {
        AuditAction action = mock(AuditAction.class);
        when(action.value()).thenReturn("");
        return action;
    }
}
