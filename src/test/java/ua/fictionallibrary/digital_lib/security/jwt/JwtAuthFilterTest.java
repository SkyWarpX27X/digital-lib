package ua.fictionallibrary.digital_lib.security.jwt;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.web.AuthenticationEntryPoint;

import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class JwtAuthFilterTest {

    private static final String SECRET = "test-secret-at-least-256-bits-long-for-hmac-sha-key";

    private final AuthenticationEntryPoint entryPoint = mock(AuthenticationEntryPoint.class);
    private final UserDetailsService userDetailsService = mock(UserDetailsService.class);
    private final FilterChain chain = mock(FilterChain.class);
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    private static MockHttpServletRequest withAuthorization(String value) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/users");
        request.addHeader(HttpHeaders.AUTHORIZATION, value);
        return request;
    }

    @Test
    void tokenWithoutSubject_continuesAsAnonymous() throws Exception {
        String token = Jwts.builder().claim("role", "ROLE_READER")
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
        var filter = new JwtAuthFilter(entryPoint, userDetailsService, new JwtValidator(SECRET));
        MockHttpServletRequest request = withAuthorization("Bearer " + token);

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(userDetailsService, entryPoint);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void tokenFailingValidation_continuesAsAnonymous() throws Exception {
        JwtValidator validator = mock(JwtValidator.class);
        when(validator.extractUsername("token")).thenReturn("reader");
        when(validator.isTokenValid(eq("token"), any())).thenReturn(false);
        when(userDetailsService.loadUserByUsername("reader"))
                .thenReturn(User.withUsername("reader").password("x").roles("READER").build());
        var filter = new JwtAuthFilter(entryPoint, userDetailsService, validator);
        MockHttpServletRequest request = withAuthorization("Bearer token");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verifyNoInteractions(entryPoint);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void nonBearerScheme_isIgnored() throws Exception {
        JwtValidator validator = mock(JwtValidator.class);
        var filter = new JwtAuthFilter(entryPoint, userDetailsService, validator);
        MockHttpServletRequest request = withAuthorization("Basic dXNlcjpwYXNz");

        filter.doFilter(request, response, chain);

        verify(chain).doFilter(request, response);
        verify(validator, never()).extractUsername(anyString());
        verifyNoInteractions(entryPoint);
    }
}
