package ua.fictionallibrary.digital_lib.digitizedbook.implementations;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.batch.infrastructure.item.database.JdbcPagingItemReader;
import org.springframework.batch.infrastructure.item.database.Order;
import org.springframework.batch.infrastructure.item.database.builder.JdbcPagingItemReaderBuilder;
import org.springframework.batch.infrastructure.item.file.FlatFileItemWriter;
import org.springframework.batch.infrastructure.item.file.builder.FlatFileItemWriterBuilder;
import org.springframework.batch.infrastructure.repeat.RepeatStatus;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.FileSystemResource;
import org.springframework.transaction.PlatformTransactionManager;
import ua.fictionallibrary.digital_lib.common.Csv;
import ua.fictionallibrary.digital_lib.filestorage.FileStorageService;
import ua.fictionallibrary.digital_lib.filestorage.StoredObject;

import javax.sql.DataSource;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Configuration(proxyBeanMethods = false)
public class DigitizedBookExportJobConfig {
    public static final String JOB_NAME = "digitizedBookExportJob";
    public static final String EXPORT_STEP = "exportDigitizedBooksStep";
    public static final String FILE_KEY = "exportFileKey";
    static final List<String> COLUMNS = List.of("id", "name", "authors", "description", "topic", "publishingYear",
            "language", "resourceType", "copyrighted", "url");
    private static final String PREFIX = "exports/";
    private static final Duration RETENTION = Duration.ofDays(7);
    private static final Logger log = LoggerFactory.getLogger(DigitizedBookExportJobConfig.class);

    record ExportRow(UUID id, String name, String authors, String description, String topic, int publishingYear,
                     String language, String resourceType, boolean copyrighted) {
    }

    @Bean
    public Job digitizedBookExportJob(JobRepository jobRepository, Step exportDigitizedBooksStep, Step uploadExportStep) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .start(exportDigitizedBooksStep)
                .next(uploadExportStep)
                .build();
    }

    @Bean
    public Step exportDigitizedBooksStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                         JdbcPagingItemReader<ExportRow> digitizedBookExportReader,
                                         FlatFileItemWriter<ExportRow> digitizedBookExportWriter) {
        return new StepBuilder(EXPORT_STEP, jobRepository)
                .<ExportRow, ExportRow>chunk(200)
                .transactionManager(transactionManager)
                .reader(digitizedBookExportReader)
                .writer(digitizedBookExportWriter)
                .build();
    }

    @Bean
    @StepScope
    public JdbcPagingItemReader<ExportRow> digitizedBookExportReader(DataSource dataSource) throws Exception {
        return new JdbcPagingItemReaderBuilder<ExportRow>()
                .name("digitizedBookExportReader")
                .dataSource(dataSource)
                .pageSize(200)
                .selectClause("""
                        SELECT b.id, b.name, b.description, b.topic, b.publishing_year, b.language, b.resource_type,
                               b.is_copyrighted, string_agg(a.name, '|' ORDER BY a.name) AS authors""")
                .fromClause("""
                        FROM digitized_books b
                        LEFT JOIN digitized_book_author ba ON ba.book_id = b.id
                        LEFT JOIN authors a ON a.author_id = ba.author_id""")
                .groupClause("GROUP BY b.id")
                .sortKeys(Map.of("id", Order.ASCENDING))
                .rowMapper((rs, i) -> new ExportRow(rs.getObject("id", UUID.class), rs.getString("name"),
                        rs.getString("authors"), rs.getString("description"), rs.getString("topic"),
                        rs.getInt("publishing_year"), rs.getString("language"), rs.getString("resource_type"),
                        rs.getBoolean("is_copyrighted")))
                .build();
    }

    @Bean
    @StepScope
    public FlatFileItemWriter<ExportRow> digitizedBookExportWriter(
            @Value("#{stepExecution.jobExecutionId}") long jobExecutionId,
            @Value("${app.base-url:}") String baseUrl) {
        return new FlatFileItemWriterBuilder<ExportRow>()
                .name("digitizedBookExportWriter")
                .resource(new FileSystemResource(localFile(jobExecutionId)))
                .encoding("UTF-8")
                .headerCallback(writer -> writer.write(Csv.BOM + Csv.line(COLUMNS)))
                .lineAggregator(Csv.aggregator(row -> Arrays.asList(row.id(), row.name(),
                        row.authors() == null ? "" : row.authors(), row.description(), row.topic(),
                        row.publishingYear(), row.language(), row.resourceType(), row.copyrighted(),
                        baseUrl + "/digitized-books/" + row.id())))
                .build();
    }

    @Bean
    public Step uploadExportStep(JobRepository jobRepository, PlatformTransactionManager transactionManager,
                                 FileStorageService fileStorageService) {
        return new StepBuilder("uploadExportStep", jobRepository)
                .tasklet((contribution, _) -> {
                    StepExecution step = contribution.getStepExecution();
                    long executionId = step.getJobExecutionId();
                    Path file = localFile(executionId);
                    String key = PREFIX + executionId + ".csv";
                    try (InputStream data = Files.newInputStream(file)) {
                        fileStorageService.store(key, data, Files.size(file), "text/csv");
                    }
                    Files.deleteIfExists(file);
                    step.getJobExecution().getExecutionContext().putString(FILE_KEY, key);
                    deleteOldExports(fileStorageService);
                    return RepeatStatus.FINISHED;
                }, transactionManager)
                .build();
    }

    private static void deleteOldExports(FileStorageService fileStorageService) {
        Instant before = Instant.now().minus(RETENTION);
        for (StoredObject object : fileStorageService.list(PREFIX)) {
            if (!object.lastModified().isBefore(before)) continue;
            try {
                fileStorageService.delete(object.key());
            } catch (RuntimeException e) {
                log.warn("Failed to delete old export {}", object.key(), e);
            }
        }
    }

    static Path localFile(long jobExecutionId) {
        return Path.of(System.getProperty("java.io.tmpdir"), "digitized-books-export-" + jobExecutionId + ".csv");
    }
}
