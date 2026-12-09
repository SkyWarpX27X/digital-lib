package ua.fictionallibrary.digital_lib.physicalbook.implementations;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.listener.JobExecutionListener;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.ItemWriter;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.FlatFileParseException;
import org.springframework.batch.infrastructure.item.file.transform.DelimitedLineTokenizer;
import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.AbstractResource;
import org.springframework.core.io.Resource;
import org.springframework.transaction.PlatformTransactionManager;
import ua.fictionallibrary.digital_lib.common.ResourceTypeValidationStrategy;
import ua.fictionallibrary.digital_lib.author.Author;
import ua.fictionallibrary.digital_lib.author.AuthorService;
import ua.fictionallibrary.digital_lib.common.Csv;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.physicalbook.*;

import java.io.InputStream;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Configuration(proxyBeanMethods = false)
public class PhysicalBookImportJobConfig {
    public static final String JOB_NAME = "physicalBookImportJob";
    public static final String IMPORT_STEP = "importPhysicalBooksStep";
    static final String[] COLUMNS = {"name", "authors", "description", "topic", "publishingYear", "language", "resourceType"};
    private static final Duration ERROR_RETENTION = Duration.ofDays(7);
    private static final Logger log = LoggerFactory.getLogger(PhysicalBookImportJobConfig.class);

    @Bean
    public Job physicalBookImportJob(JobRepository jobRepository, Step cleanupImportErrorsStep, Step importPhysicalBooksStep,
                                     PhysicalBookService physicalBookService, FileStorageService fileStorageService) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(cleanupImportErrorsStep)
                .next(importPhysicalBooksStep)
                .listener(new JobExecutionListener() {
                    @Override
                    public void afterJob(JobExecution execution) {
                        summarize(execution);
                        physicalBookService.refreshFilterOptions();
                        if (execution.getStatus() == BatchStatus.COMPLETED)
                            fileStorageService.delete(execution.getJobParameters().getString("fileKey"));
                    }
                })
                .build();
    }

    @Bean
    public Step cleanupImportErrorsStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                        PhysicalBookImportErrorRepository errors) {
        return new StepBuilder("cleanupImportErrorsStep", jobRepository)
                .tasklet((_, _) -> {
                    long deleted = errors.deleteByCreatedAtBefore(Instant.now().minus(ERROR_RETENTION));
                    log.debug("Deleted {} import errors older than {}", deleted, ERROR_RETENTION);
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }

    @Bean
    public Step importPhysicalBooksStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                        FlatFileItemReader<PhysicalBookCsvRow> physicalBookCsvReader,
                                        PhysicalBookImportProcessor physicalBookImportProcessor,
                                        ImportSkipListener importSkipListener,
                                        PhysicalBookRepository repository, AuthorService authorService,
                                        @Value("${app.batch.import.skip-limit}") long skipLimit) {
        return new StepBuilder(IMPORT_STEP, jobRepository)
                .<PhysicalBookCsvRow, ImportItem>chunk(100)
                .transactionManager(transactionManager)
                .reader(physicalBookCsvReader)
                .processor(physicalBookImportProcessor)
                .writer(writer(repository, authorService))
                .faultTolerant()
                .skip(InvalidCsvRowException.class, FlatFileParseException.class)
                .skipLimit(skipLimit)
                .listener(importSkipListener)
                .build();
    }

    @Bean
    @StepScope
    public FlatFileItemReader<PhysicalBookCsvRow> physicalBookCsvReader(
            @Value("#{jobParameters['fileKey']}") String fileKey, FileStorageService fileStorageService) {
        Resource resource = new AbstractResource() {
            @Override
            public String getDescription() {
                return "S3 object " + fileKey;
            }

            @Override
            public boolean exists() {
                return true;
            }

            @Override
            public InputStream getInputStream() {
                return fileStorageService.load(fileKey);
            }
        };
        DelimitedLineTokenizer tokenizer = Csv.tokenizer(COLUMNS);
        return Csv.reader("physicalBookCsvReader", resource, (line, lineNumber) -> {
            FieldSet f = tokenizer.tokenize(line);
            return new PhysicalBookCsvRow(lineNumber, line, f.readRawString(0), f.readRawString(1), f.readRawString(2),
                    f.readRawString(3), f.readRawString(4), f.readRawString(5), f.readRawString(6));
        });
    }

    @Bean
    @StepScope
    public PhysicalBookImportProcessor physicalBookImportProcessor(PhysicalBookRepository repository,
                                                                   List<ResourceTypeValidationStrategy> strategies) {
        return new PhysicalBookImportProcessor(repository, strategies);
    }

    @Bean
    @StepScope
    public ImportSkipListener importSkipListener(PhysicalBookImportErrorRepository errors) {
        return new ImportSkipListener(errors);
    }

    private static ItemWriter<ImportItem> writer(PhysicalBookRepository repository, AuthorService authorService) {
        return chunk -> {
            List<String> names = chunk.getItems().stream().flatMap(i -> i.authorNames().stream()).distinct().toList();
            Map<String, Author> byName = authorService.findOrCreate(names).stream()
                    .collect(Collectors.toMap(Author::getName, Function.identity()));
            List<PhysicalBook> books = chunk.getItems().stream().map(item -> {
                item.book().setAuthors(item.authorNames().stream().map(byName::get).collect(Collectors.toSet()));
                return item.book();
            }).toList();
            repository.saveAll(books);
        };
    }

    private static void summarize(JobExecution execution) {
        StepExecution step = execution.getStepExecutions().stream()
                .filter(s -> s.getStepName().equals(IMPORT_STEP)).findFirst().orElse(null);
        if (step == null) {
            log.info("Physical book import {} finished with {}", execution.getId(), execution.getStatus());
            return;
        }
        log.info("Physical book import {} finished with {}: read {}, saved {}, duplicates {}, errors {}",
                execution.getId(), execution.getStatus(), step.getReadCount(), step.getWriteCount(),
                step.getFilterCount(), step.getSkipCount());
    }
}
