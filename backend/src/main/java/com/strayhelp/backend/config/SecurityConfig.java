package com.strayhelp.backend.config;

import jakarta.servlet.http.HttpServletResponse;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.io.IOException;
import java.util.List;

// Spring Security 7 style: no WebSecurityConfigurerAdapter (deleted), no
// .and() chaining (removed). Instead we expose a SecurityFilterChain bean
// and configure each concern with a lambda.
@Configuration
public class SecurityConfig {

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   JwtAuthenticationConverter jwtAuthenticationConverter) throws Exception {
        http
                // CSRF protection defends cookie-based sessions: the browser
                // attaches cookies automatically, so a malicious site could
                // trigger requests "as" the user. We use no cookies - the JWT
                // must be added to the Authorization header by our own JS,
                // which another site can't do - so CSRF tokens add nothing.
                .csrf(AbstractHttpConfigurer::disable)

                // Use the CorsConfigurationSource bean below. Must be done
                // here: Security's filters run BEFORE Spring MVC, so MVC-level
                // CORS config would never see blocked preflight requests.
                .cors(Customizer.withDefaults())

                // STATELESS: never create an HttpSession. Every request must
                // prove who it is with its own token.
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))

                // Turn off the browser login popup and the HTML login page
                // Spring would otherwise provide - this is a JSON API.
                .httpBasic(AbstractHttpConfigurer::disable)
                .formLogin(AbstractHttpConfigurer::disable)

                // Rules are checked top to bottom; the first match wins.
                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login").permitAll()
                        // Must come BEFORE the GET /api/pets/** rule, which would
                        // otherwise match /api/pets/mine first and make it public.
                        .requestMatchers(HttpMethod.GET, "/api/pets/mine").authenticated()
                        .requestMatchers(HttpMethod.GET, "/api/pets/**").permitAll()
                        // Spring Boot forwards unhandled errors to /error. If that
                        // path were secured, e.g. a 404 for an unknown URL would be
                        // reported to anonymous callers as 401 instead.
                        .requestMatchers("/error").permitAll()
                        .anyRequest().authenticated())

                // Resource server = read "Authorization: Bearer <jwt>", verify it
                // with the JwtDecoder bean (JwtConfig), and log the request in.
                .oauth2ResourceServer(oauth2 -> oauth2
                        .jwt(jwt -> jwt.jwtAuthenticationConverter(jwtAuthenticationConverter))
                        // Missing/invalid/expired token -> our JSON 401
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()))

                // Same handlers for requests that never carried a token at all.
                .exceptionHandling(ex -> ex
                        .authenticationEntryPoint(authenticationEntryPoint())
                        .accessDeniedHandler(accessDeniedHandler()));

        return http.build();
    }

    // 401 = "we don't know who you are" (no token, bad token, expired token).
    // These run inside the security filters, before any controller, so
    // @RestControllerAdvice can't handle them - we write the JSON ourselves.
    private AuthenticationEntryPoint authenticationEntryPoint() {
        return (request, response, authException) ->
                writeJsonError(response, HttpServletResponse.SC_UNAUTHORIZED, "Authentication required");
    }

    // 403 = "we know who you are, but you're not allowed" (e.g. USER calling
    // an ADMIN-only endpoint in Phase 5).
    private AccessDeniedHandler accessDeniedHandler() {
        return (request, response, accessDeniedException) ->
                writeJsonError(response, HttpServletResponse.SC_FORBIDDEN, "Access denied");
    }

    private static void writeJsonError(HttpServletResponse response, int status, String message) throws IOException {
        response.setStatus(status);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding("UTF-8");
        // Fixed, known-safe strings only, so hand-written JSON is fine here.
        response.getWriter().write("{\"error\":\"" + message + "\"}");
    }

    // CORS (Cross-Origin Resource Sharing): browsers block a page on one
    // origin (scheme+host+port, e.g. http://localhost:3000) from calling an
    // API on another (http://localhost:8080) unless the API opts in. For
    // non-simple requests (PUT/PATCH/DELETE, JSON bodies, Authorization
    // header) the browser first sends an OPTIONS "preflight" asking
    // permission; this configuration is what answers it.
    // The origin is listed explicitly (never "*") so random websites can't
    // call the API from a visitor's browser.
    // (Replaces the old WebMvcConfigurer-based WebConfig, which Security's
    // filter chain would have bypassed.)
    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(List.of("http://localhost:3000"));   // future Next.js frontend
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE"));
        config.setAllowedHeaders(List.of("Authorization", "Content-Type"));
        config.setAllowCredentials(false);   // no cookies; the token travels in a header

        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/api/**", config);
        return source;
    }
}
