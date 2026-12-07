package ua.fictionallibrary.digital_lib.physicalbook.implementations;

import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.JobExecutionException;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.util.unit.DataSize;
import org.springframework.web.multipart.MultipartFile;
import ua.fictionallibrary.digital_lib.audit.AuditAction;
import ua.fictionallibrary.digital_lib.common.BatchConfig;
import ua.fictionallibrary.digital_lib.common.JobStarted;
import ua.fictionallibrary.digital_lib.exception.InvalidUploadException;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookImportErrorRepository;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookImportService;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportErrorResponse;
import ua.fictionallibrary.digital_lib.physicalbook.dto.ImportStatusResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.Locale;
import java.util.UUID;

import static ua.fictionallibrary.digital_lib.physicalbook.implementations.PhysicalBookImportJobConfig.IMPORT_STEP;
import static ua.fictionallibrary.digital_lib.physicalbook.implementations.PhysicalBookImportJobConfig.JOB_NAME;

@Service
public class PhysicalBookImportServiceImpl implements PhysicalBookImportService {
    private final FileStorageService fileStorageService;
    private final JobOperator jobOperator;
    private final Job job;
    private final JobRepository jobRepository;
    private final PhysicalBookImportErrorRepository errors;
    private final DataSize maxFileSize;

    public PhysicalBookImportServiceImpl(FileStorageService fileStorageService, JobOperator jobOperator,
                                         @Qualifier(JOB_NAME) Job job, JobRepository jobRepository,
                                         PhysicalBookImportErrorRepository errors,
                                         @Value("${app.batch.import.max-file-size}") DataSize maxFileSize) {
        this.fileStorageService = fileStorageService;
        this.jobOperator = jobOperator;
        this.job = job;
        this.jobRepository = jobRepository;
        this.errors = errors;
        this.maxFileSize = maxFileSize;
    }

    @Override
    @AuditAction
    public JobStarted startImport(MultipartFile file, UUID userId) {
        validate(file);
        String fileKey = "imports/" + UUID.randomUUID() + ".csv";
        try (InputStream data = file.getInputStream()) {
            fileStorageService.store(fileKey, data, file.getSize(), "text/csv");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        JobParameters parameters = new JobParametersBuilder()
                .addString("fileKey", fileKey)
                .addString("requestedBy", userId.toString())
                .addLong("run.id", System.currentTimeMillis())
                .toJobParameters();
        try {
            return new JobStarted(jobOperator.start(job, parameters).getId());
        } catch (JobExecutionException e) {
            fileStorageService.delete(fileKey);
            throw new IllegalStateException("Failed to start physical book import", e);
        }
    }

    private void validate(MultipartFile file) {
        String name = file.getOriginalFilename();
        if (file.isEmpty())
            throw new InvalidUploadException("Файл порожній");
        if (name == null || !name.toLowerCase(Locale.ROOT).endsWith(".csv"))
            throw new InvalidUploadException("Підтримуються лише файли .csv");
        if (file.getSize() > maxFileSize.toBytes())
            throw new InvalidUploadException("Файл більший за " + maxFileSize.toMegabytes() + " МБ");
    }

    @Override
    public ImportStatusResponse getStatus(long executionId) {
        JobExecution execution = BatchConfig.requireExecution(jobRepository, executionId, JOB_NAME);
        StepExecution step = execution.getStepExecutions().stream()
                .filter(s -> s.getStepName().equals(IMPORT_STEP)).findFirst().orElse(null);
        return new ImportStatusResponse(
                execution.getStatus().name(),
                step == null ? 0 : step.getReadCount(),
                step == null ? 0 : step.getWriteCount(),
                step == null ? 0 : step.getFilterCount(),
                step == null ? 0 : step.getSkipCount(),
                execution.getStartTime(),
                execution.getEndTime());
    }

    @Override
    public Page<ImportErrorResponse> getErrors(long executionId, Pageable pageable) {
        BatchConfig.requireExecution(jobRepository, executionId, JOB_NAME);
        Pageable byLine = PageRequest.of(pageable.getPageNumber(), pageable.getPageSize(), Sort.by("lineNumber"));
        return errors.findByExecutionId(executionId, byLine)
                .map(e -> new ImportErrorResponse(e.getLineNumber(), e.getRawLine(), e.getReason()));
    }
}
