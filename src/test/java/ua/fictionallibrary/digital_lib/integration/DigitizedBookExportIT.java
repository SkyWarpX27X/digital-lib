package ua.fictionallibrary.digital_lib.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.job.JobInstance;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.infrastructure.item.ExecutionContext;
import org.springframework.batch.infrastructure.item.file.FlatFileItemReader;
import org.springframework.batch.infrastructure.item.file.mapping.DefaultLineMapper;
import org.springframework.batch.infrastructure.item.file.mapping.PassThroughFieldSetMapper;
import org.springframework.batch.infrastructure.item.file.transform.FieldSet;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.http.HttpHeaders;
import ua.fictionallibrary.digital_lib.common.Csv;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.UUID;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class DigitizedBookExportIT extends AbstractFlowIT {
    private static final String URL = "/api/v1/digitized-books/export";
    private static final String[] COLUMNS = {"id", "name", "authors", "description", "topic", "publishingYear",
            "language", "resourceType", "copyrighted", "url"};

    @Autowired
    private JobRepository jobRepository;

    @BeforeEach
    void setUp() {
        InMemoryStorage.wire(fileStorageService);
    }

    @Test
    void exportsCatalogueToCsvThatParsesBack() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        UUID first = insertBook("Перша", "Простий опис", "Автор Б " + suffix, "Автор А " + suffix);
        UUID second = insertBook("Друга", "Опис; з \"лапками\"", "Автор В " + suffix);

        String body = mockMvc.perform(post(URL).with(asDigitalArchiveDepartment()))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.executionId")).longValue();

        mockMvc.perform(get(URL + "/" + id).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.writeCount").value(2));

        byte[] file = mockMvc.perform(get(URL + "/" + id + "/file").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CONTENT_DISPOSITION,
                        org.hamcrest.Matchers.startsWith("attachment; filename=\"digitized-books-")))
                .andReturn().getResponse().getContentAsByteArray();

        String text = new String(file, UTF_8);
        assertThat(text).startsWith(Csv.BOM + String.join(";", COLUMNS));
        assertThat(text).doesNotContain("pdf");

        List<FieldSet> rows = readBack(file);
        assertThat(rows).hasSize(2);
        FieldSet a = rows.stream().filter(r -> Objects.equals(r.readString("id"), first.toString())).findFirst().orElseThrow();
        FieldSet b = rows.stream().filter(r -> Objects.equals(r.readString("id"), second.toString())).findFirst().orElseThrow();
        assertThat(a.readString("authors")).isEqualTo("Автор А " + suffix + "|Автор Б " + suffix);
        assertThat(a.readString("url")).endsWith("/digitized-books/" + first);
        assertThat(b.readString("description")).isEqualTo("Опис; з \"лапками\"");
        assertThat(b.readString("copyrighted")).isEqualTo("false");
    }

    @Test
    void fileIsConflictUntilCompleted() throws Exception {
        JobParameters parameters = new JobParametersBuilder().addLong("run.id", System.nanoTime()).toJobParameters();
        JobInstance instance = jobRepository.createJobInstance("digitizedBookExportJob", parameters);
        long id = jobRepository.createJobExecution(instance, parameters, new ExecutionContext()).getId();

        mockMvc.perform(get(URL + "/" + id + "/file").with(asAdmin())).andExpect(status().isConflict());
    }

    @Test
    void readerAndAnonymousAreDenied() throws Exception {
        mockMvc.perform(post(URL).with(asReader())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL + "/1").with(asReader())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL + "/1/file")).andExpect(status().isUnauthorized());
    }

    private List<FieldSet> readBack(byte[] file) throws Exception {
        DefaultLineMapper<FieldSet> mapper = new DefaultLineMapper<>();
        mapper.setLineTokenizer(Csv.tokenizer(COLUMNS));
        mapper.setFieldSetMapper(new PassThroughFieldSetMapper());
        FlatFileItemReader<FieldSet> reader = Csv.reader("readBack", new ByteArrayResource(file), mapper);
        reader.open(new ExecutionContext());
        List<FieldSet> rows = new ArrayList<>();
        for (FieldSet row; (row = reader.read()) != null; ) rows.add(row);
        reader.close();
        return rows;
    }

    private UUID insertBook(String name, String description, String... authors) {
        UUID id = UUID.randomUUID();
        jdbc.sql("""
                INSERT INTO digitized_books
                  (id, name, description, topic, publishing_year, language, resource_type, is_copyrighted, pdf_key)
                VALUES (:id, :name, :description, 'Тема', 1990, 'Українська', 'Книга', false, :pdfKey)""")
                .param("id", id).param("name", name).param("description", description)
                .param("pdfKey", "digitized-books/" + id + "/book.pdf").update();
        for (String author : authors) {
            UUID authorId = UUID.randomUUID();
            jdbc.sql("INSERT INTO authors (author_id, name) VALUES (:id, :name)").param("id", authorId).param("name", author).update();
            jdbc.sql("INSERT INTO digitized_book_author (book_id, author_id) VALUES (:book, :author)")
                    .param("book", id).param("author", authorId).update();
        }
        return id;
    }
}
