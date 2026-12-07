package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.http.MediaType;
import ua.fictionallibrary.digital_lib.digitizedbook.DigitizedBookService;
import ua.fictionallibrary.digital_lib.physicalbook.PhysicalBookService;

import java.util.UUID;

import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class FilterOptionsIT extends AbstractIT {

    private static final String PHYSICAL_URL = "/api/v1/physical-books/filter-options";
    private static final String DIGITIZED_URL = "/api/v1/digitized-books/filter-options";

    @Autowired
    private CacheManager cacheManager;

    @Autowired
    private PhysicalBookService physicalBookService;

    @Autowired
    private DigitizedBookService digitizedBookService;

    @BeforeEach
    void clearCaches() {
        cacheManager.getCacheNames().forEach(name -> cacheManager.getCache(name).clear());
    }

    private static String unique(String prefix) {
        return prefix + " " + UUID.randomUUID().toString().substring(0, 8);
    }

    private void insertPhysicalBook(String topic, String language, String resourceType) {
        jdbc.sql("""
                INSERT INTO physical_books (id, name, description, topic, publishing_year, language, resource_type)
                VALUES (:id, 'Book', 'desc', :topic, 1950, :language, :resourceType)
                """)
                .param("id", UUID.randomUUID()).param("topic", topic)
                .param("language", language).param("resourceType", resourceType)
                .update();
    }

    private void insertDigitizedBook(String topic, String language) {
        jdbc.sql("""
                INSERT INTO digitized_books
                  (id, name, description, topic, publishing_year, language, resource_type, is_copyrighted, pdf_key)
                VALUES (:id, 'Book', 'desc', :topic, 1950, :language, 'Книга', false, 'digitized-books/x/book.pdf')
                """)
                .param("id", UUID.randomUUID()).param("topic", topic).param("language", language)
                .update();
    }

    @Test
    void physical_returnsDistinctValuesOfCatalogue() throws Exception {
        String topic = unique("Topic");
        String language = unique("lang");
        insertPhysicalBook(topic, language, "Стародрук");
        insertPhysicalBook(topic, language, "Стародрук");

        mockMvc.perform(get(PHYSICAL_URL).with(asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics").value(hasItem(topic)))
                .andExpect(jsonPath("$.languages").value(hasItem(language)))
                .andExpect(jsonPath("$.resourceTypes").value(hasItem("Стародрук")))
                .andExpect(jsonPath("$.topics[?(@ == '" + topic + "')]").value(org.hamcrest.Matchers.hasSize(1)));
    }

    @Test
    void physical_anonymous_returns401() throws Exception {
        mockMvc.perform(get(PHYSICAL_URL)).andExpect(status().isUnauthorized());
    }

    @Test
    void physical_addingBook_evictsCachedOptions() throws Exception {
        mockMvc.perform(get(PHYSICAL_URL).with(asReader())).andExpect(status().isOk());

        String topic = unique("Topic");
        mockMvc.perform(post("/api/v1/physical-books").with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"name": "Fresh", "authors": ["Someone"], "description": "d", "topic": "%s",
                                 "publishingYear": 1950, "language": "ukr", "resourceType": "Книга"}
                                """.formatted(topic)))
                .andExpect(status().isCreated());

        mockMvc.perform(get(PHYSICAL_URL).with(asReader()))
                .andExpect(jsonPath("$.topics").value(hasItem(topic)));
    }

    @Test
    void physical_cachedOptions_areServedUntilRefreshed() throws Exception {
        mockMvc.perform(get(PHYSICAL_URL).with(asReader())).andExpect(status().isOk());

        String topic = unique("Topic");
        insertPhysicalBook(topic, "ukr", "Книга");
        mockMvc.perform(get(PHYSICAL_URL).with(asReader()))
                .andExpect(jsonPath("$.topics").value(not(hasItem(topic))));

        physicalBookService.refreshFilterOptions();

        mockMvc.perform(get(PHYSICAL_URL).with(asReader()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics").value(hasItem(topic)));
    }

    @Test
    void digitized_isPublicAndReturnsDistinctValues() throws Exception {
        String topic = unique("Topic");
        String language = unique("lang");
        insertDigitizedBook(topic, language);

        mockMvc.perform(get(DIGITIZED_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics").value(hasItem(topic)))
                .andExpect(jsonPath("$.languages").value(hasItem(language)))
                .andExpect(jsonPath("$.resourceTypes").value(hasItem("Книга")));
    }

    @Test
    void digitized_cachedOptions_areServedUntilRefreshed() throws Exception {
        mockMvc.perform(get(DIGITIZED_URL)).andExpect(status().isOk());

        String topic = unique("Topic");
        insertDigitizedBook(topic, "ukr");
        mockMvc.perform(get(DIGITIZED_URL))
                .andExpect(jsonPath("$.topics").value(not(hasItem(topic))));

        digitizedBookService.refreshFilterOptions();

        mockMvc.perform(get(DIGITIZED_URL))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.topics").value(hasItem(topic)));
    }
}
