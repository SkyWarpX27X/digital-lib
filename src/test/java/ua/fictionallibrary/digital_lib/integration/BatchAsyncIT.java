package ua.fictionallibrary.digital_lib.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.ApplicationContext;
import org.springframework.core.task.TaskExecutor;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.test.context.TestPropertySource;
import ua.fictionallibrary.digital_lib.common.Csv;

import java.time.Duration;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@TestPropertySource(properties = "app.batch.async=true")
@ExtendWith(OutputCaptureExtension.class)
class BatchAsyncIT extends AbstractFlowIT {
    private static final String URL = "/api/v1/physical-books/import";
    private static final String REQUEST_ID = "batch-async-test";

    @Autowired
    @Qualifier("batchTaskExecutor")
    private TaskExecutor batchTaskExecutor;
    @Autowired
    private ApplicationContext context;

    @BeforeEach
    void setUp() {
        InMemoryStorage.wire(fileStorageService);
    }

    @Test
    void usesThreadPoolAndKeepsApplicationTaskExecutor() {
        assertThat(batchTaskExecutor).isInstanceOf(ThreadPoolTaskExecutor.class);
        assertThat(context.containsBean("applicationTaskExecutor")).isTrue();
    }

    @Test
    void importRunsInBackgroundWithRequestMdc(CapturedOutput output) throws Exception {
        String csv = Csv.BOM + """
                name;authors;description;topic;publishingYear;language;resourceType
                Асинхронна;Автор Асинхронний;Опис;Тема;2001;Українська;Книга
                """;
        String body = mockMvc.perform(multipart(URL)
                        .file(new MockMultipartFile("file", "books.csv", "text/csv", csv.getBytes(UTF_8)))
                        .header("X-Request-Id", REQUEST_ID)
                        .with(asDigitalArchiveDepartment()))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.executionId")).longValue();

        var auth = asAdmin();
        await().atMost(Duration.ofSeconds(10)).untilAsserted(() -> {
            String status = mockMvc.perform(get(URL + "/" + id).with(auth))
                    .andReturn().getResponse().getContentAsString();
            assertThat((String) JsonPath.read(status, "$.status")).isEqualTo("COMPLETED");
            assertThat((Integer) JsonPath.read(status, "$.writeCount")).isEqualTo(1);
        });

        await().atMost(Duration.ofSeconds(5)).untilAsserted(() -> assertThat(output.getAll().lines()
                .filter(line -> line.contains("Physical book import " + id + " finished")))
                .singleElement().asString().contains("[" + REQUEST_ID + "]"));
    }
}
