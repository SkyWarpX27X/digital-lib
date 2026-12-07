package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class LibraryCardIT extends AbstractIT {

    private static final String URL = "/api/v1/users/{userId}/library-card";

    private static final String UPDATED_CARD = """
            {"email": "new@example.com", "postcode": "79000", "birthYear": "1985",
             "livingAddress": "Lviv", "workOrStudyAddress": "Campus", "organisation": "LNU", "workPosition": "Student"}
            """;

    private UUID createCard(String username) throws Exception {
        UUID ownerId = userId(username);
        mockMvc.perform(post(URL, ownerId).with(bearerFor(username))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"email": "%s@example.com", "postcode": "01001", "birthYear": "1990", "livingAddress": "Kyiv"}
                                """.formatted(username)))
                .andExpect(status().isCreated());
        return ownerId;
    }

    @Test
    void get_ownCard_returnsIt() throws Exception {
        String username = createUser(UserRole.READER);
        UUID ownerId = createCard(username);

        mockMvc.perform(get(URL, ownerId).with(bearerFor(username)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(ownerId.toString()))
                .andExpect(jsonPath("$.email").value(username + "@example.com"))
                .andExpect(jsonPath("$.postcode").value("01001"))
                .andExpect(jsonPath("$.birthYear").value("1990"))
                .andExpect(jsonPath("$.livingAddress").value("Kyiv"));
    }

    @Test
    void get_anyCard_asAdmin_returnsIt() throws Exception {
        UUID ownerId = createCard(createUser(UserRole.READER));

        mockMvc.perform(get(URL, ownerId).with(asAdmin()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ownerId").value(ownerId.toString()));
    }

    @Test
    void get_otherReadersCard_returns403() throws Exception {
        UUID ownerId = createCard(createUser(UserRole.READER));

        mockMvc.perform(get(URL, ownerId).with(asReader())).andExpect(status().isForbidden());
    }

    @Test
    void get_staffOtherThanAdmin_returns403() throws Exception {
        UUID ownerId = createCard(createUser(UserRole.READER));

        mockMvc.perform(get(URL, ownerId).with(asBookDeliveryDepartment())).andExpect(status().isForbidden());
    }

    @Test
    void get_anonymous_returns401() throws Exception {
        mockMvc.perform(get(URL, UUID.randomUUID())).andExpect(status().isUnauthorized());
    }

    @Test
    void get_userWithoutCard_returns404() throws Exception {
        String username = createUser(UserRole.READER);

        mockMvc.perform(get(URL, userId(username)).with(bearerFor(username))).andExpect(status().isNotFound());
    }

    @Test
    void update_ownCard_changesRow() throws Exception {
        String username = createUser(UserRole.READER);
        UUID ownerId = createCard(username);

        mockMvc.perform(put(URL, ownerId).with(bearerFor(username))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATED_CARD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new@example.com"))
                .andExpect(jsonPath("$.organisation").value("LNU"));
        flush();

        Map<String, Object> row = jdbc.sql("SELECT * FROM library_cards WHERE owner_id = :id")
                .param("id", ownerId).query().singleRow();
        assertThat(row)
                .containsEntry("email", "new@example.com")
                .containsEntry("living_address", "Lviv")
                .containsEntry("work_or_study_address", "Campus")
                .containsEntry("organisation", "LNU")
                .containsEntry("work_position", "Student");
    }

    @Test
    void update_asAdmin_changesOtherUsersCard() throws Exception {
        UUID ownerId = createCard(createUser(UserRole.READER));

        mockMvc.perform(put(URL, ownerId).with(asAdmin())
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATED_CARD))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.postcode").value("79000"));
    }

    @Test
    void update_otherReadersCard_returns403AndKeepsRow() throws Exception {
        String owner = createUser(UserRole.READER);
        UUID ownerId = createCard(owner);

        mockMvc.perform(put(URL, ownerId).with(asReader())
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATED_CARD))
                .andExpect(status().isForbidden());
        flush();

        assertThat(jdbc.sql("SELECT email FROM library_cards WHERE owner_id = :id").param("id", ownerId)
                .query(String.class).single()).isEqualTo(owner + "@example.com");
    }

    @Test
    void update_invalidEmail_returns400() throws Exception {
        String username = createUser(UserRole.READER);
        UUID ownerId = createCard(username);

        mockMvc.perform(put(URL, ownerId).with(bearerFor(username))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(UPDATED_CARD.replace("new@example.com", "not-an-email")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void update_userWithoutCard_returns404() throws Exception {
        String username = createUser(UserRole.READER);

        mockMvc.perform(put(URL, userId(username)).with(bearerFor(username))
                        .contentType(MediaType.APPLICATION_JSON).content(UPDATED_CARD))
                .andExpect(status().isNotFound());
    }
}
