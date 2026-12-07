package ua.fictionallibrary.digital_lib.integration;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.RequestPostProcessor;
import ua.fictionallibrary.digital_lib.user.UserRole;

import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class AuthEdgeCasesIT extends AbstractIT {

    private static final String LOGIN_URL = "/api/v1/auth/login";

    @Autowired
    private PasswordEncoder passwordEncoder;

    private String createUserWithPassword(String password) {
        String username = createUser(UserRole.READER);
        jdbc.sql("UPDATE users SET password = :password WHERE username = :username")
                .param("password", passwordEncoder.encode(password)).param("username", username)
                .update();
        return username;
    }

    private ResultActions login(String body) throws Exception {
        return mockMvc.perform(post(LOGIN_URL).contentType(MediaType.APPLICATION_JSON).content(body));
    }

    @Test
    void login_correctCredentials_withSurroundingSpacesInUsername_returnsToken() throws Exception {
        String username = createUserWithPassword("secret123");

        login("""
                {"username": "  %s ", "password": "secret123"}
                """.formatted(username))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").exists());
    }

    @Test
    void login_wrongPassword_returns401() throws Exception {
        String username = createUserWithPassword("secret123");

        login("""
                {"username": "%s", "password": "wrong"}
                """.formatted(username))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_unknownUser_returns401() throws Exception {
        login("""
                {"username": "nobody_%s", "password": "secret123"}
                """.formatted(UUID.randomUUID()))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_missingPassword_returns401() throws Exception {
        String username = createUserWithPassword("secret123");

        login("""
                {"username": "%s"}
                """.formatted(username))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void login_emptyJsonBody_returns401() throws Exception {
        login("null").andExpect(status().isUnauthorized());
    }

    @Test
    void login_malformedJson_returns401() throws Exception {
        login("{\"username\": ").andExpect(status().isUnauthorized());
    }

    @Test
    void tokenOfDeletedUser_returns401() throws Exception {
        String username = createUser(UserRole.READER);
        UUID id = userId(username);
        RequestPostProcessor token = bearerFor(username);
        jdbc.sql("DELETE FROM users WHERE id = :id").param("id", id).update();
        entityManager.clear();

        mockMvc.perform(get("/api/v1/digitized-books").with(token))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidSort_returns400ProblemDetail() throws Exception {
        mockMvc.perform(get("/api/v1/physical-books").param("sort", "password,asc").with(asReader()))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.title").value("Invalid sort"));
    }
}
