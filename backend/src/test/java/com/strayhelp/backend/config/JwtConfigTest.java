package com.strayhelp.backend.config;

import com.strayhelp.backend.model.Role;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.service.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;

import javax.crypto.SecretKey;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

// Plain unit test of the real JWT beans, wired by hand (no Spring context):
// sign a token, verify it, and check the claims and the ROLE_ mapping.
class JwtConfigTest {

    private static final String SECRET = "test-only-secret-0123456789-abcdefghijklmnop";

    private final JwtConfig config = new JwtConfig();

    @Test
    void shortSecret_failsFast() {
        assertThatThrownBy(() -> JwtConfig.buildSecretKey("too-short"))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32 bytes");
    }

    @Test
    void token_roundTrip_hasClaims_andRoleAuthority() {
        SecretKey key = JwtConfig.buildSecretKey(SECRET);
        JwtService jwtService = new JwtService(config.jwtEncoder(key), new JwtProperties(SECRET, 60));
        JwtDecoder decoder = config.jwtDecoder(key);

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("asha@example.com");
        user.setRole(Role.ADMIN);

        // decode() verifies the signature and expiry; it throws if either is bad.
        Jwt jwt = decoder.decode(jwtService.generateToken(user));

        assertThat(jwt.getSubject()).isEqualTo(user.getId().toString());
        assertThat(jwt.getClaimAsString("email")).isEqualTo("asha@example.com");
        assertThat(jwt.getClaimAsString("role")).isEqualTo("ADMIN");
        assertThat(jwt.getExpiresAt()).isAfter(jwt.getIssuedAt());

        // contains, not containsExactly: Spring Security 7 also adds a
        // "FACTOR_BEARER" authority (records HOW the user authenticated,
        // for its multi-factor support). Our role mapping just has to be there.
        assertThat(config.jwtAuthenticationConverter().convert(jwt).getAuthorities())
                .extracting(GrantedAuthority::getAuthority)
                .contains("ROLE_ADMIN")
                .doesNotContain("SCOPE_ADMIN");
    }

    @Test
    void tokenSignedWithOtherSecret_isRejected() {
        SecretKey key = JwtConfig.buildSecretKey(SECRET);
        SecretKey otherKey = JwtConfig.buildSecretKey("another-secret-that-is-long-enough-1234567");

        User user = new User();
        user.setId(UUID.randomUUID());
        user.setEmail("x@example.com");
        user.setRole(Role.USER);

        String forged = new JwtService(config.jwtEncoder(otherKey), new JwtProperties(SECRET, 60))
                .generateToken(user);

        assertThatThrownBy(() -> config.jwtDecoder(key).decode(forged))
                .isInstanceOf(org.springframework.security.oauth2.jwt.JwtException.class);
    }
}
