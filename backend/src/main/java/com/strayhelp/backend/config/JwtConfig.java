package com.strayhelp.backend.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;

// All JWT plumbing lives here. We use HS256 = HMAC-SHA256: ONE shared secret
// both signs tokens (encoder, at login) and verifies them (decoder, on every
// request). Fine for a single backend; if other services ever had to verify
// tokens without being able to mint them, we'd switch to RS256 (key pair).
@Configuration
@EnableConfigurationProperties(JwtProperties.class)
public class JwtConfig {

    // HS256 needs a key of at least 256 bits = 32 bytes. A shorter secret is
    // brute-forceable, so we refuse to start rather than run insecurely.
    static final int MIN_SECRET_BYTES = 32;

    @Bean
    public SecretKey jwtSecretKey(JwtProperties properties) {
        return buildSecretKey(properties.secret());
    }

    // Static + package-visible so unit tests can build the same key without Spring.
    static SecretKey buildSecretKey(String secret) {
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < MIN_SECRET_BYTES) {
            // Thrown while the bean is being created -> the app fails to start
            // with this message, instead of failing later on the first login.
            throw new IllegalStateException(
                    "app.jwt.secret (JWT_SECRET) must be at least " + MIN_SECRET_BYTES + " bytes long");
        }
        // "HmacSHA256" is the JCA algorithm name matching JWT's HS256.
        return new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    // Signs tokens. Used by JwtService at login.
    @Bean
    public JwtEncoder jwtEncoder(SecretKey jwtSecretKey) {
        return NimbusJwtEncoder.withSecretKey(jwtSecretKey)
                .algorithm(MacAlgorithm.HS256)
                .build();
    }

    // Verifies tokens. Spring Security's resource-server support finds this
    // bean automatically and, for every request carrying
    // "Authorization: Bearer <token>", checks the signature and the "exp"
    // claim before the request reaches a controller.
    @Bean
    public JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
        return NimbusJwtDecoder.withSecretKey(jwtSecretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();
    }

    // Turns a verified token into the logged-in user's "authorities".
    // By default Spring reads the "scope" claim and prefixes "SCOPE_".
    // We instead read our "role" claim ("USER") and prefix "ROLE_", giving
    // authority "ROLE_USER" - the convention hasRole("ADMIN") checks expect.
    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter authorities = new JwtGrantedAuthoritiesConverter();
        authorities.setAuthoritiesClaimName("role");
        authorities.setAuthorityPrefix("ROLE_");

        JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
        converter.setJwtGrantedAuthoritiesConverter(authorities);
        return converter;
    }
}
