package ua.fictionallibrary.digital_lib.service;

import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobInstanceAlreadyCompleteException;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.util.unit.DataSize;
import ua.fictionallibrary.digital_lib.digitizedbook.implementations.DigitizedBookExportServiceImpl;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookImportErrorRepository;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportStatusResponse;
import ua.fictionallibrary.digital_lib.physicalbook.implementations.PhysicalBookImportServiceImpl;
import ua.fictionallibrary.digital_lib.starter.exception.DataNotFoundException;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static ua.fictionallibrary.digital_lib.physicalbook.implementations.PhysicalBookImportJobConfig.JOB_NAME;

class BatchJobServicesTest {

    private final FileStorageService storage = mock(FileStorageService.class);
    private final JobOperator jobOperator = mock(JobOperator.class);
    private final Job job = mock(Job.class);
    private final JobRepository jobRepository = mock(JobRepository.class);

    private final PhysicalBookImportServiceImpl importService = new PhysicalBookImportServiceImpl(
            storage, jobOperator, job, jobRepository, mock(PhysicalBookImportErrorRepository.class), DataSize.ofBytes(10));

    private static MockMultipartFile csv(byte[] content) {
        return new MockMultipartFile("file", "books.csv", "text/csv", content);
    }

    @Test
    void import_fileOverLimit_isRejectedBeforeStoring() {
        assertThatThrownBy(() -> importService.startImport(csv(new byte[11]), UUID.randomUUID()))
                .isInstanceOf(InvalidUploadException.class);
        verifyNoInteractions(storage, jobOperator);
    }

    @Test
    void import_fileAtLimit_isAccepted() throws Exception {
        JobExecution execution = new JobExecution(7L, new JobInstance(1L, JOB_NAME), new JobParameters());
        when(jobOperator.start(eq(job), any(JobParameters.class))).thenReturn(execution);

        assertThat(importService.startImport(csv(new byte[10]), UUID.randomUUID()).executionId()).isEqualTo(7L);
    }

    @Test
    void import_jobFailsToStart_deletesStoredFile() throws Exception {
        when(jobOperator.start(eq(job), any(JobParameters.class)))
                .thenThrow(new JobInstanceAlreadyCompleteException("already complete"));

        assertThatThrownBy(() -> importService.startImport(csv("a,b".getBytes()), UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class)
                .hasCauseInstanceOf(JobInstanceAlreadyCompleteException.class);

        verify(storage).store(startsWith("imports/"), any(), eq(3L), eq("text/csv"));
        verify(storage).delete(startsWith("imports/"));
    }

    @Test
    void importStatus_beforeStepStarted_reportsZeroCounts() {
        JobExecution execution = new JobExecution(7L, new JobInstance(1L, JOB_NAME), new JobParameters());
        when(jobRepository.getJobExecution(7L)).thenReturn(execution);

        ImportStatusResponse status = importService.getStatus(7L);

        assertThat(status.status()).isEqualTo("STARTING");
        assertThat(status.readCount()).isZero();
        assertThat(status.writeCount()).isZero();
        assertThat(status.duplicateCount()).isZero();
        assertThat(status.skipCount()).isZero();
    }

    @Test
    void importStatus_ofAnotherJob_isNotFound() {
        JobExecution execution = new JobExecution(7L, new JobInstance(1L, "otherJob"), new JobParameters());
        when(jobRepository.getJobExecution(7L)).thenReturn(execution);

        assertThatThrownBy(() -> importService.getStatus(7L)).isInstanceOf(DataNotFoundException.class);
    }

    @Test
    void export_jobFailsToStart_isWrapped() throws Exception {
        DigitizedBookExportServiceImpl exportService =
                new DigitizedBookExportServiceImpl(jobOperator, job, jobRepository, storage);
        when(jobOperator.start(eq(job), any(JobParameters.class)))
                .thenThrow(new JobInstanceAlreadyCompleteException("already complete"));

        assertThatThrownBy(() -> exportService.startExport(UUID.randomUUID()))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Failed to start digitized book export");
    }
}
