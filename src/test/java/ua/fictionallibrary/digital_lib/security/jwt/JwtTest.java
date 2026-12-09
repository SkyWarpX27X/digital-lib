package ua.fictionallibrary.digital_lib.security.jwt;

import io.jsonwebtoken.ExpiredJwtException;
import io.jsonwebtoken.MalformedJwtException;
import io.jsonwebtoken.security.SignatureException;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

class JwtTest {

    private static final String SECRET = "test-secret-at-least-256-bits-long-for-hmac-sha-key";
    private static final String OTHER_SECRET = "another-secret-at-least-256-bits-long-for-hmac-key";

    private final JwtService service = new JwtService(SECRET, 15);
    private final JwtValidator validator = new JwtValidator(SECRET);

    private static UserDetails user(String username) {
        return User.withUsername(username).password("x").roles("READER").build();
    }

    @Test
    void tokenRoundTrip() {
        String token = service.generateToken(user("reader"));

        assertThat(validator.extractUsername(token)).isEqualTo("reader");
        assertThat(validator.isTokenValid(token, user("reader"))).isTrue();
    }

    @Test
    void tokenCarriesRoleClaim() {
        String token = service.generateToken(user("reader"));

        assertThat(validator.extractAllClaims(token).get("role").toString().contains("ROLE_READER")).isTrue();
    }

    @Test
    void expirationMatchesConfig() {
        assertThat(service.getExpirationInSeconds()).isEqualTo(900);
    }

    @Test
    void tokenForAnotherUserInvalid() {
        String token = service.generateToken(user("reader"));

        assertThat(validator.isTokenValid(token, user("someone-else"))).isFalse();
    }

    @Test
    void expiredTokenRejected() {
        String token = new JwtService(SECRET, -1).generateToken(user("reader"));

        assertThatExceptionOfType(ExpiredJwtException.class).isThrownBy(() -> validator.extractUsername(token));
    }

    @Test
    void tokenSignedWithOtherKeyRejected() {
        String token = new JwtService(OTHER_SECRET, 15).generateToken(user("reader"));

        assertThatExceptionOfType(SignatureException.class).isThrownBy(() -> validator.extractUsername(token));
    }

    @Test
    void tamperedPayloadRejected() {
        String[] parts = service.generateToken(user("reader")).split("\\.");
        String forgedPayload = java.util.Base64.getUrlEncoder().withoutPadding()
                .encodeToString("{\"sub\":\"admin\"}".getBytes());
        String forged = parts[0] + "." + forgedPayload + "." + parts[2];

        assertThatExceptionOfType(SignatureException.class).isThrownBy(() -> validator.extractUsername(forged));
    }

    @Test
    void garbageTokenRejected() {
        assertThatExceptionOfType(MalformedJwtException.class).isThrownBy(() -> validator.extractUsername("not.a.jwt"));
    }

    @Test
    void shortSecretRefusedAtStartup() {
        assertThatExceptionOfType(io.jsonwebtoken.security.WeakKeyException.class)
                .isThrownBy(() -> new JwtValidator("too-short"));
    }
}