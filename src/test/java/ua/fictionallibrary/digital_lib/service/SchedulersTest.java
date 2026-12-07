package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import ua.fictionallibrary.digital_lib.audit.AuditLogService;
import ua.fictionallibrary.digital_lib.audit.AuditRetentionScheduler;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookService;
import ua.fictionallibrary.digital_lib.digitizedbook.StorageIntegrityCheckScheduler;
import ua.fictionallibrary.digital_lib.digitizedbook.StorageOrphanCleanupScheduler;
import ua.fictionallibrary.digital_lib.logging.LogLevelResetScheduler;
import ua.fictionallibrary.digital_lib.logging.LogLevelResetService;
import ua.fictionallibrary.digital_lib.logging.ResourceMonitorScheduler;
import ua.fictionallibrary.digital_lib.logging.ResourceMonitorService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookService;

import java.time.Duration;
import java.time.Instant;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class SchedulersTest {

    @Test
    void auditRetention_purgesExpired() {
        AuditLogService service = mock(AuditLogService.class);
        new AuditRetentionScheduler(service).run();
        verify(service).purgeExpired();
    }

    @Test
    void storageOrphanCleanup_passesConfiguredMinAge() {
        DigitizedBookService service = mock(DigitizedBookService.class);
        new StorageOrphanCleanupScheduler(service, Duration.ofHours(6)).run();
        verify(service).cleanupOrphanedFiles(Duration.ofHours(6));
    }

    @Test
    void storageIntegrityCheck_checksStorage() {
        DigitizedBookService service = mock(DigitizedBookService.class);
        new StorageIntegrityCheckScheduler(service).run();
        verify(service).checkStorageIntegrity();
    }

    @Test
    void digitizedFilterOptionsRefresh_refreshes() {
        DigitizedBookService service = mock(DigitizedBookService.class);
        new ua.fictionallibrary.digital_lib.digitizedbook.FilterOptionsRefreshScheduler(service).run();
        verify(service).refreshFilterOptions();
    }

    @Test
    void physicalFilterOptionsRefresh_refreshes() {
        PhysicalBookService service = mock(PhysicalBookService.class);
        new ua.fictionallibrary.digital_lib.physicalbook.FilterOptionsRefreshScheduler(service).run();
        verify(service).refreshFilterOptions();
    }

    @Test
    void resourceMonitor_checks() {
        ResourceMonitorService service = mock(ResourceMonitorService.class);
        new ResourceMonitorScheduler(service).run();
        verify(service).check();
    }

    @Test
    void logLevelReset_checksWithCurrentTime() {
        LogLevelResetService service = mock(LogLevelResetService.class);
        new LogLevelResetScheduler(service).run();
        verify(service).check(any(Instant.class));
    }
}
