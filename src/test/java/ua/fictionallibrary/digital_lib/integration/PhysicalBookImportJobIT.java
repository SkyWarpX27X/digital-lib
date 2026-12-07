package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.batch.test.JobOperatorTestUtils;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import ua.fictionallibrary.digital_lib.common.Csv;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

class PhysicalBookImportJobIT extends AbstractFlowIT {
    private static final String HEADER = "name;authors;description;topic;publishingYear;language;resourceType\n";

    @Autowired
    private JobOperator jobOperator;
    @Autowired
    private JobRepository jobRepository;
    private JobOperatorTestUtils jobOperatorTestUtils;
    @Autowired
    @Qualifier("physicalBookImportJob")
    private Job importJob;

    private Map<String, byte[]> files;
    private String suffix;

    @BeforeEach
    void setUp() {
        jobOperatorTestUtils = new JobOperatorTestUtils(jobOperator, jobRepository);
        jobOperatorTestUtils.setJob(importJob);
        files = InMemoryStorage.wire(fileStorageService);
        suffix = UUID.randomUUID().toString().substring(0, 8);
    }

    @Test
    void importsValidRowsSkipsInvalidAndFiltersDuplicates() throws Exception {
        insertPhysicalBook("Існуюча", 2000, "Автор А " + suffix);
        String csv = sampleCsv();
        int before = countBooks();

        JobExecution execution = run(csv);

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(counts(execution)).isEqualTo(new Counts(4, 2, 2));
        assertThat(countBooks()).isEqualTo(before + 4);
        assertThat(jdbc.sql("SELECT line_number FROM physical_book_import_errors WHERE execution_id = :id ORDER BY line_number")
                .param("id", execution.getId()).query(Long.class).list()).containsExactly(5L, 6L);
        assertThat(jdbc.sql("SELECT description FROM physical_books WHERE name = 'Книга; з крапкою з комою'")
                .query(String.class).single()).isEqualTo("Опис з \"лапками\"");
        assertThat(jdbc.sql("""
                SELECT count(*) FROM physical_book_author pba JOIN physical_books b ON b.id = pba.book_id
                WHERE b.name = 'Книга 1'""").query(Integer.class).single()).isEqualTo(2);
        assertThat(files).isEmpty(); // the uploaded file is removed after a completed import

        JobExecution again = run(csv);

        assertThat(again.getStatus()).isEqualTo(BatchStatus.COMPLETED);
        assertThat(counts(again)).isEqualTo(new Counts(0, 6, 2));
        assertThat(countBooks()).isEqualTo(before + 4);
    }

    @Test
    void cleanupStepDeletesQuarantineOlderThanWeek() throws Exception {
        insertError(Instant.now().minus(8, ChronoUnit.DAYS));
        insertError(Instant.now().minus(1, ChronoUnit.DAYS));

        run("");

        assertThat(jdbc.sql("SELECT count(*) FROM physical_book_import_errors WHERE execution_id = -1")
                .query(Integer.class).single()).isEqualTo(1);
    }

    @Test
    void failsWhenSkipLimitExceeded() throws Exception {
        String csv = IntStream.rangeClosed(1, 60)
                .mapToObj(i -> "Книга " + i + ";Автор;Опис;Тема;2000;Українська;Журнал\n")
                .collect(Collectors.joining());

        JobExecution execution = run(csv);

        assertThat(execution.getStatus()).isEqualTo(BatchStatus.FAILED);
        assertThat(files).isNotEmpty(); // kept for a restart
    }

    private String sampleCsv() {
        String a = "Автор А " + suffix, b = "Автор Б " + suffix;
        return String.join("\n", List.of(
                "Книга 1;" + a + "|" + b + ";Опис;Тема;2001;Українська;Книга",
                "Книга 2;Автор В " + suffix + ";Опис;Тема;2002;Англійська;Книга",
                "Стара;Автор Г " + suffix + ";Опис;Тема;1700;Латина;Стародрук",
                "Книга 3;Автор Д;Опис;Тема;2003;Українська;Журнал",
                "Книга 4;Автор Е;Опис;Тема;2999;Українська;Книга",
                "існуюча;" + a.toLowerCase() + ";Опис;Тема;2000;Українська;Книга",
                "книга 1;" + b + "|" + a + ";Опис;Тема;2001;Українська;Книга",
                "\"Книга; з крапкою з комою\";Автор Ж " + suffix + ";\"Опис з \"\"лапками\"\"\";Тема;2004;Українська;Книга"
        )) + "\n";
    }

    private JobExecution run(String rows) throws Exception {
        String key = "imports/" + UUID.randomUUID() + ".csv";
        files.put(key, (Csv.BOM + HEADER + rows).getBytes(UTF_8));
        return jobOperatorTestUtils.startJob(new JobParametersBuilder()
                .addString("fileKey", key)
                .addString("requestedBy", "test")
                .addLong("run.id", System.nanoTime())
                .toJobParameters());
    }

    record Counts(long write, long filter, long skip) {}

    private static Counts counts(JobExecution execution) {
        StepExecution step = execution.getStepExecutions().stream()
                .filter(s -> s.getStepName().equals("importPhysicalBooksStep")).findFirst().orElseThrow();
        return new Counts(step.getWriteCount(), step.getFilterCount(), step.getSkipCount());
    }

    private int countBooks() {
        return jdbc.sql("SELECT count(*) FROM physical_books").query(Integer.class).single();
    }

    private void insertPhysicalBook(String name, int year, String author) {
        UUID bookId = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO physical_books (id, name, description, topic, publishing_year, language, resource_type)
                VALUES (:id, :name, 'desc', 'Тема', :year, 'Українська', 'Книга')""")
                .param("id", bookId).param("name", name).param("year", year).update();
        jdbc.sql("INSERT INTO authors (author_id, name) VALUES (:id, :name) ON CONFLICT (name) DO NOTHING")
                .param("id", UUID.randomUUID()).param("name", author).update();
        jdbc.sql("INSERT INTO physical_book_author (book_id, author_id) SELECT :bookId, author_id FROM authors WHERE name = :name")
                .param("bookId", bookId).param("name", author).update();
    }

    private void insertError(Instant createdAt) {
        jdbc.sql("""
                INSERT INTO physical_book_import_errors (id, execution_id, line_number, raw_line, reason, created_at)
                VALUES (:id, -1, 2, 'raw', 'reason', :createdAt)""")
                .param("id", UUID.randomUUID()).param("createdAt", Timestamp.from(createdAt)).update();
    }
}
