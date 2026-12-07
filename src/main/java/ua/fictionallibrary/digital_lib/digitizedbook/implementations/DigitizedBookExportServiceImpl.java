package ua.fictionallibrary.digital_lib.digitizedbook.implementations;

import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Service;
import ua.fictionallibrary.digital_lib.common.BatchConfig;
import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookExportService;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.ExportStatusResponse;
import ua.fictionallibrary.digital_lib.digitizedbook.dto.StoredFile;
import ua.fictionallibrary.digital_lib.exception.JobNotCompletedException;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;

import java.util.UUID;

import static ua.fictionallibrary.digital_lib.digitizedbook.implementations.DigitizedBookExportJobConfig.*;

@Service
public class DigitizedBookExportServiceImpl implements DigitizedBookExportService {
    private final JobOperator jobOperator;
    private final Job job;
    private final JobRepository jobRepository;
    private final FileStorageService fileStorageService;

    public DigitizedBookExportServiceImpl(JobOperator jobOperator, @Qualifier(JOB_NAME) Job job,
                                          JobRepository jobRepository, FileStorageService fileStorageService) {
        this.jobOperator = jobOperator;
        this.job = job;
        this.jobRepository = jobRepository;
        this.fileStorageService = fileStorageService;
    }

    @Override
    public JobStarted startExport(UUID userId) {
        try {
            return new JobStarted(jobOperator.start(job, new JobParametersBuilder()
                    .addString("requestedBy", userId.toString())
                    .addLong("run.id", System.currentTimeMillis())
                    .toJobParameters()).getId());
        } catch (JobExecutionException e) {
            throw new IllegalStateException("Failed to start digitized book export", e);
        }
    }

    @Override
    public ExportStatusResponse getStatus(long executionId) {
        JobExecution execution = BatchConfig.requireExecution(jobRepository, executionId, JOB_NAME);
        long written = execution.getStepExecutions().stream()
                .filter(s -> s.getStepName().equals(EXPORT_STEP)).mapToLong(StepExecution::getWriteCount).sum();
        return new ExportStatusResponse(execution.getStatus().name(), written, execution.getStartTime(),
                execution.getEndTime());
    }

    @Override
    public StoredFile getFile(long executionId) {
        JobExecution execution = BatchConfig.requireExecution(jobRepository, executionId, JOB_NAME);
        if (execution.getStatus() != BatchStatus.COMPLETED)
            throw new JobNotCompletedException("Export is not completed: " + execution.getStatus());
        String key = execution.getExecutionContext().getString(FILE_KEY);
        return new StoredFile(fileStorageService.load(key), "text/csv");
    }
}
