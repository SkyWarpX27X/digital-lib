package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.Test;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class SpaFallbackIT extends AbstractIT {

    private static final String ROOT_DIV = "<div id=\"root\"></div>";

    @Test
    void clientRoute_servesIndexHtml() throws Exception {
        mockMvc.perform(get("/physical-books/new"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString(ROOT_DIV)));
    }

    @Test
    void existingStaticFile_isServedAsIs() throws Exception {
        mockMvc.perform(get("/physical-books-template.csv"))
                .andExpect(status().isOk())
                .andExpect(content().string(org.hamcrest.Matchers.not(containsString(ROOT_DIV))));
    }

    @Test
    void missingFileWithExtension_returns404() throws Exception {
        mockMvc.perform(get("/assets/missing.js")).andExpect(status().isNotFound());
    }
}
