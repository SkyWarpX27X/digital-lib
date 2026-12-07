package ua.fictionallibrary.digital_lib.integration;

import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import ua.fictionallibrary.digital_lib.common.Csv;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class PhysicalBookImportIT extends AbstractFlowIT {
    private static final String URL = "/api/v1/physical-books/import";
    private static final String CSV = Csv.BOM + """
            name;authors;description;topic;publishingYear;language;resourceType
            Імпортована;Автор Імпорту;Опис;Тема;2001;Українська;Книга
            Погана;Автор;Опис;Тема;рік;Українська;Книга
            Неповна;Автор
            """;

    @BeforeEach
    void setUp() {
        InMemoryStorage.wire(fileStorageService);
    }

    @Test
    void startsImportAndReportsStatusAndErrors() throws Exception {
        String body = mockMvc.perform(multipart(URL).file(csv("books.csv", CSV)).with(asDigitalArchiveDepartment()))
                .andExpect(status().isAccepted())
                .andExpect(jsonPath("$.executionId").isNumber())
                .andReturn().getResponse().getContentAsString();
        long id = ((Number) JsonPath.read(body, "$.executionId")).longValue();

        mockMvc.perform(get(URL + "/" + id).with(asBookDeliveryDepartment()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andExpect(jsonPath("$.writeCount").value(1))
                .andExpect(jsonPath("$.duplicateCount").value(0))
                .andExpect(jsonPath("$.skipCount").value(2));

        mockMvc.perform(get(URL + "/" + id + "/errors").param("size", "1").with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.totalElements").value(2))
                .andExpect(jsonPath("$.content[0].lineNumber").value(3))
                .andExpect(jsonPath("$.content[0].rawLine").value("Погана;Автор;Опис;Тема;рік;Українська;Книга"));
    }

    @Test
    void rejectsNonCsvAndEmptyFiles() throws Exception {
        mockMvc.perform(multipart(URL).file(csv("books.txt", CSV)).with(asAdmin()))
                .andExpect(status().isUnprocessableContent());
        mockMvc.perform(multipart(URL).file(csv("books.csv", "")).with(asAdmin()))
                .andExpect(status().isUnprocessableContent());
    }

    @Test
    void readerAndAnonymousAreDenied() throws Exception {
        mockMvc.perform(multipart(URL).file(csv("books.csv", CSV)).with(asReader())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL + "/1").with(asReader())).andExpect(status().isForbidden());
        mockMvc.perform(get(URL + "/1")).andExpect(status().isUnauthorized());
    }

    @Test
    void exportExecutionIsNotVisibleThroughImportEndpoints() throws Exception {
        String body = mockMvc.perform(post("/api/v1/digitized-books/export").with(asAdmin()))
                .andExpect(status().isAccepted())
                .andReturn().getResponse().getContentAsString();
        long exportId = ((Number) JsonPath.read(body, "$.executionId")).longValue();

        mockMvc.perform(get(URL + "/" + exportId).with(asAdmin())).andExpect(status().isNotFound());
        mockMvc.perform(get(URL + "/" + exportId + "/errors").with(asAdmin())).andExpect(status().isNotFound());
    }

    private static MockMultipartFile csv(String name, String content) {
        return new MockMultipartFile("file", name, "text/csv", content.getBytes(UTF_8));
    }
}
