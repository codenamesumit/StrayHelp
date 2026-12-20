package com.strayhelp.backend.service;

import com.strayhelp.backend.config.JwtProperties;
import com.strayhelp.backend.model.User;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

// Creates (signs) JWTs. Verifying them is not done here: Spring Security's
// resource server does that automatically with the JwtDecoder bean.
@Service
@RequiredArgsConstructor
public class JwtService {

    private final JwtEncoder jwtEncoder;
    private final JwtProperties jwtProperties;

    public long expiresInSeconds() {
        return jwtProperties.expirationMinutes() * 60;
    }

    public String generateToken(User user) {
        Instant now = Instant.now();

        // A JWT is header.payload.signature (each Base64URL-encoded).
        // The payload "claims" are readable by anyone holding the token - they
        // are signed, NOT encrypted - so never put secrets in here.
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer("strayhelp")
                .subject(user.getId().toString())   // "sub": who the token is about
                .issuedAt(now)                       // "iat"
                .expiresAt(now.plus(jwtProperties.expirationMinutes(), ChronoUnit.MINUTES)) // "exp"
                .claim("email", user.getEmail())
                .claim("role", user.getRole().name()) // read back by JwtAuthenticationConverter
                .build();

        // Header says which algorithm signed it; must match the decoder (HS256).
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();

        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }
}
