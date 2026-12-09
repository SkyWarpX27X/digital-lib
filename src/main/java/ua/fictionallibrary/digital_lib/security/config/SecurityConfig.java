package ua.fictionallibrary.digital_lib.security.config;

import org.springframework.boot.security.autoconfigure.actuate.web.servlet.EndpointRequest;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import ua.fictionallibrary.digital_lib.security.jwt.JwtAuthFilter;
import ua.fictionallibrary.digital_lib.security.jwt.JwtLoginFilter;
import ua.fictionallibrary.digital_lib.user.UserRole;

@Configuration(proxyBeanMethods = false)
@EnableMethodSecurity
public class SecurityConfig {
    private static final String READER = UserRole.READER.name();
    private static final String DIGITAL_ARCHIVE = UserRole.DIGITAL_ARCHIVE_DEPARTMENT.name();
    private static final String BOOK_DELIVERY = UserRole.BOOK_DELIVERY_DEPARTMENT.name();
    private static final String ADMIN = UserRole.ADMIN.name();

    @Bean
    @Order(1)
    public SecurityFilterChain apiSecurityFilterChain(HttpSecurity http,
                                                      JwtAuthFilter jwtAuthFilter,
                                                      JwtLoginFilter jwtLoginFilter,
                                                      AuthenticationEntryPoint authenticationEntryPoint,
                                                      AccessDeniedHandler accessDeniedHandler) {
        return http
                .securityMatcher("/api/**")
                .cors(Customizer.withDefaults())
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.GET, "/api/v1/auth/me").authenticated()
                        .requestMatchers("/api/v1/auth/**").permitAll()
                        .requestMatchers(HttpMethod.GET,  "/api/v1/users").hasRole(ADMIN)
                        .requestMatchers(HttpMethod.POST, "/api/v1/users").permitAll()
                        .requestMatchers(HttpMethod.GET, "/api/v1/users/{id}").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/v1/users/{id}").authenticated()
                        .requestMatchers(HttpMethod.PATCH, "/api/v1/users/{id}").hasRole(ADMIN)

                        .requestMatchers("/api/v1/users/{userId}/library-card").hasAnyRole(READER, ADMIN)
                        .requestMatchers(HttpMethod.GET, "/api/v1/library-cards").hasRole(ADMIN)

                        .requestMatchers(HttpMethod.POST, "/api/v1/bookmark").hasRole(READER)
                        .requestMatchers(HttpMethod.GET, "/api/v1/bookmark").hasRole(READER)
                        .requestMatchers("/api/v1/bookmark/{userId}/{bookId}").hasAnyRole(READER, ADMIN)

                        .requestMatchers("/api/v1/favorites", "/api/v1/favorites/{bookId}").hasRole(READER)

                        .requestMatchers(HttpMethod.POST, "/api/v1/book-orders").hasRole(READER)
                        .requestMatchers(HttpMethod.GET,  "/api/v1/book-orders").hasAnyRole(BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.GET,  "/api/v1/book-orders/my").hasRole(READER)
                        .requestMatchers(HttpMethod.GET,  "/api/v1/book-orders/{id}").hasAnyRole(READER, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.PATCH,"/api/v1/book-orders/{id}").hasAnyRole(READER, BOOK_DELIVERY, ADMIN)

                        .requestMatchers(HttpMethod.POST,   "/api/v1/physical-books/import").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.GET,    "/api/v1/physical-books/import/**").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.GET,    "/api/v1/physical-books/**").authenticated()
                        .requestMatchers(HttpMethod.POST,   "/api/v1/physical-books").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.PUT,    "/api/v1/physical-books/{id}").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/physical-books/{id}").hasRole(ADMIN)

                        .requestMatchers(HttpMethod.POST,   "/api/v1/digitized-books/export").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.GET,    "/api/v1/digitized-books/export/**").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.GET,    "/api/v1/digitized-books/**").permitAll()
                        .requestMatchers(HttpMethod.POST,   "/api/v1/digitized-books").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.PUT,    "/api/v1/digitized-books/{id}").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.PUT,    "/api/v1/digitized-books/{id}/cover").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .requestMatchers(HttpMethod.DELETE, "/api/v1/digitized-books/{id}").hasRole(ADMIN)

                        .requestMatchers("/api/v1/cover-analyses").hasAnyRole(DIGITAL_ARCHIVE, BOOK_DELIVERY, ADMIN)
                        .anyRequest().denyAll()
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterAt(jwtLoginFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(2)
    public SecurityFilterChain actuatorSecurityFilterChain(HttpSecurity http,
                                                           JwtAuthFilter jwtAuthFilter,
                                                           AuthenticationEntryPoint authenticationEntryPoint,
                                                           AccessDeniedHandler accessDeniedHandler) {
        return http
                .securityMatcher("/actuator/**")
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(EndpointRequest.to("health", "info")).permitAll()
                        .requestMatchers(EndpointRequest.toAnyEndpoint()).hasRole(ADMIN)
                        .anyRequest().denyAll()
                )
                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class)
                .build();
    }

    @Bean
    @Order(3)
    public SecurityFilterChain webSecurityFilterChain(HttpSecurity http) {
        return http
                .csrf(AbstractHttpConfigurer::disable)
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(auth -> auth
                        .anyRequest().permitAll()
                )
                .build();
    }

    @Bean
    public FilterRegistrationBean<JwtAuthFilter> jwtAuthFilterRegistration(JwtAuthFilter filter) {
        FilterRegistrationBean<JwtAuthFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<JwtLoginFilter> jwtLoginFilterRegistration(JwtLoginFilter filter) {
        FilterRegistrationBean<JwtLoginFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration) {
        return authenticationConfiguration.getAuthenticationManager();
    }
}