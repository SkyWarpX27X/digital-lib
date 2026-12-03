package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MvcResult;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;

public class RequestIdFilterIT extends AbstractIT {
    private static final String HEADER = "X-Request-Id";
    private static final String URL = "/api/v1/digitized-books";

    private String requestIdFor(String sent) throws Exception {
        var request = get(URL);
        if (sent != null) request.header(HEADER, sent);
        MvcResult result = mockMvc.perform(request).andReturn();
        return result.getResponse().getHeader(HEADER);
    }

    @Test
    void withoutHeader_generatesUuid() throws Exception {
        String id = requestIdFor(null);
        assertThat(id).isNotBlank();
        UUID.fromString(id);
    }

    @Test
    void validHeader_isEchoedBack() throws Exception {
        mockMvc.perform(get(URL).header(HEADER, "abc-123-DEF"))
                .andExpect(header().string(HEADER, "abc-123-DEF"));
    }

    @Test
    void invalidHeader_isReplaced() throws Exception {
        assertThat(requestIdFor("<script>")).isNotEqualTo("<script>").matches("[0-9a-f-]{36}");
        String tooLong = "a".repeat(65);
        assertThat(requestIdFor(tooLong)).isNotEqualTo(tooLong).matches("[0-9a-f-]{36}");
    }

    @Test
    void unauthorizedResponse_alsoCarriesRequestId() throws Exception {
        mockMvc.perform(get("/api/v1/users"))
                .andExpect(header().exists(HEADER));
    }
}
