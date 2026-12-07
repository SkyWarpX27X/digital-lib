package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.UserMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.ai.content.Media;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@Import(CoverAnalysisIT.StubChatModelConfig.class)
class CoverAnalysisIT extends AbstractIT {

    private static final String URL = "/api/v1/cover-analyses";
    private static final String SUGGESTION_JSON = """
            {
              "name": "Тигролови",
              "authors": ["Іван Багряний"],
              "topic": "Історичний пригодницький роман",
              "publishingYear": 1944,
              "language": "Українська",
              "resourceType": "Книга",
              "confidence": 0.9,
              "notes": "Титульна сторінка"
            }
            """;

    private static final String MODEL_ERROR = "#model-error";
    private static final String INVALID_JSON = "#invalid-json";
    private static final String NULL_RESPONSE = "#null-response";

    @TestConfiguration
    static class StubChatModelConfig {
        @Bean
        @Primary
        ChatModel stubChatModel() {
            return prompt -> {
                List<Media> images = prompt.getInstructions().stream()
                        .filter(UserMessage.class::isInstance)
                        .map(UserMessage.class::cast)
                        .flatMap(message -> message.getMedia().stream())
                        .filter(media -> "image".equals(media.getMimeType().getType()))
                        .toList();
                if (images.size() != 1)
                    throw new IllegalStateException("Expected exactly one image in the prompt, got " + images.size());

                String image = new String(images.getFirst().getDataAsByteArray(), StandardCharsets.ISO_8859_1);
                if (image.endsWith(MODEL_ERROR))
                    throw new RuntimeException("Gemini unavailable");

                String answer = image.endsWith(INVALID_JSON) ? "not a json"
                        : image.endsWith(NULL_RESPONSE) ? "null"
                        : SUGGESTION_JSON;
                return new ChatResponse(List.of(new Generation(new AssistantMessage(answer))));
            };
        }
    }

    @Test
    void analyze_success_returnsSuggestionForCurrentUserAndStoresRow() throws Exception {
        String username = createUser(UserRole.DIGITAL_ARCHIVE_DEPARTMENT);
        UUID userId = userId(username);

        String id = analyzePng("title.png", bearerFor(username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("SUCCESS"))
                .andExpect(jsonPath("$.fileName").value("title.png"))
                .andExpect(jsonPath("$.contentType").value("image/png"))
                .andExpect(jsonPath("$.suggestion.name").value("Тигролови"))
                .andExpect(jsonPath("$.suggestion.authors[0]").value("Іван Багряний"))
                .andExpect(jsonPath("$.suggestion.topic").value("Історичний пригодницький роман"))
                .andExpect(jsonPath("$.suggestion.publishingYear").value(1944))
                .andExpect(jsonPath("$.suggestion.language").value("Українська"))
                .andExpect(jsonPath("$.suggestion.resourceType").value("Книга"))
                .andExpect(jsonPath("$.suggestion.confidence").value(0.9))
                .andExpect(jsonPath("$.createdBy").value(userId.toString()))
                .andExpect(jsonPath("$.createdByName").value(username))
                .andExpect(jsonPath("$.createdAt").exists())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body).get("id").asString());

        Map<String, Object> row = row(UUID.fromString(id));
        assertThat(row).containsEntry("file_name", "title.png");
        assertThat(row).containsEntry("content_type", "image/png");
        assertThat(row).containsEntry("status", "SUCCESS");
        assertThat(row).containsEntry("suggested_name", "Тигролови");
        assertThat(row).containsEntry("created_by", userId);
        assertThat(((Number) row.get("processing_ms")).longValue()).isGreaterThanOrEqualTo(0);
        assertThat(row.get("error_message")).isNull();
        assertThat(row.get("created_at")).isNotNull();
        assertThat(jdbc.sql("SELECT suggested_authors FROM cover_analysis_suggested_authors WHERE analysis_id = :id")
                .param("id", UUID.fromString(id)).query(String.class).list()).containsExactly("Іван Багряний");
    }

    @Test
    void analyze_modelThrows_returnsFallbackAndStoresError() throws Exception {
        String id = analyzePng("title.png", MODEL_ERROR, asBookDeliveryDepartment())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FALLBACK"))
                .andExpect(jsonPath("$.suggestion.authors").isEmpty())
                .andExpect(jsonPath("$.suggestion.name").doesNotExist())
                .andExpect(jsonPath("$.errorMessage").doesNotExist())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body).get("id").asString());

        Map<String, Object> row = row(UUID.fromString(id));
        assertThat(row).containsEntry("status", "FALLBACK");
        assertThat(row.get("error_message")).isNotNull();
    }

    @Test
    void analyze_invalidJson_returnsFallback() throws Exception {
        analyzePng("title.png", INVALID_JSON, asAdmin())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FALLBACK"))
                .andExpect(jsonPath("$.suggestion.authors").isEmpty());
    }

    @Test
    void analyze_modelReturnsNothing_returnsFallbackAndStoresReason() throws Exception {
        String id = analyzePng("title.png", NULL_RESPONSE, asDigitalArchiveDepartment())
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("FALLBACK"))
                .andExpect(jsonPath("$.suggestion.authors").isEmpty())
                .andReturn().getResponse().getContentAsString()
                .transform(body -> objectMapper.readTree(body).get("id").asString());

        assertThat(row(UUID.fromString(id))).containsEntry("error_message", "Model returned no response.");
    }

    @Test
    void analyze_invalidFile_returns422ProblemDetailAndStoresNothing() throws Exception {
        mockMvc.perform(multipart(URL)
                        .file(new MockMultipartFile("file", "book.pdf", "application/pdf", TestFiles.samplePdf()))
                        .with(asDigitalArchiveDepartment()))
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.detail").exists());

        assertThat(countRows()).isZero();
    }

    @Test
    void analyze_byReader_returns403AndStoresNothing() throws Exception {
        analyzePng("title.png", asReader()).andExpect(status().isForbidden());
        assertThat(countRows()).isZero();
    }

    @Test
    void analyze_anonymous_returns401AndStoresNothing() throws Exception {
        analyzePng("title.png", request -> request).andExpect(status().isUnauthorized());
        assertThat(countRows()).isZero();
    }

    @Test
    void history_byReader_returns403() throws Exception {
        mockMvc.perform(get(URL).with(asReader())).andExpect(status().isForbidden());
    }

    @Test
    void history_anonymous_returns401() throws Exception {
        mockMvc.perform(get(URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void history_filtersByStatusAndPages() throws Exception {
        RequestPostProcessor archive = asDigitalArchiveDepartment();
        analyzePng("ok.png", archive).andExpect(status().isOk());
        analyzePng("fail-1.png", MODEL_ERROR, archive).andExpect(status().isOk());
        analyzePng("fail-2.png", MODEL_ERROR, archive).andExpect(status().isOk());

        mockMvc.perform(get(URL).param("status", "FALLBACK").param("size", "1").with(archive))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content.length()").value(1))
                .andExpect(jsonPath("$.content[0].status").value("FALLBACK"))
                .andExpect(jsonPath("$.content[0].fileName").value("fail-2.png"))
                .andExpect(jsonPath("$.page.size").value(1))
                .andExpect(jsonPath("$.page.totalElements").value(2));
    }

    @Test
    void history_capsSizeAndIgnoresClientSort() throws Exception {
        RequestPostProcessor admin = asAdmin();
        analyzePng("a.png", admin).andExpect(status().isOk());
        analyzePng("b.png", admin).andExpect(status().isOk());

        mockMvc.perform(get(URL).param("size", "500").param("sort", "fileName,asc").with(admin))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.page.size").value(50))
                .andExpect(jsonPath("$.content[0].fileName").value("b.png"))
                .andExpect(jsonPath("$.content[1].fileName").value("a.png"));
    }

    private ResultActions analyzePng(String fileName, RequestPostProcessor auth) throws Exception {
        return analyzePng(fileName, "", auth);
    }

    private ResultActions analyzePng(String fileName, String marker, RequestPostProcessor auth) throws Exception {
        return mockMvc.perform(multipart(URL)
                .file(new MockMultipartFile("file", fileName, "image/png", pngWithMarker(marker)))
                .with(auth));
    }

    private static byte[] pngWithMarker(String marker) throws IOException {
        var out = new ByteArrayOutputStream();
        out.write(TestFiles.coverPng());
        out.write(marker.getBytes(StandardCharsets.ISO_8859_1));
        return out.toByteArray();
    }

    private long countRows() {
        flush();
        return jdbc.sql("SELECT count(*) FROM cover_analyses").query(Long.class).single();
    }

    private Map<String, Object> row(UUID id) {
        flush();
        return jdbc.sql("""
                        SELECT file_name, content_type, suggested_name, status, error_message, processing_ms,
                               created_at, created_by
                        FROM cover_analyses WHERE id = :id
                        """)
                .param("id", id).query().singleRow();
    }
}
