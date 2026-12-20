package com.strayhelp.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

// @ConfigurationProperties binds every "app.jwt.*" key from application.yaml
// onto this record, type-converted: app.jwt.secret -> secret,
// app.jwt.expiration-minutes -> expirationMinutes (kebab-case maps to camelCase).
// A record (immutable, Java 16+) fits: config is read once and never changes.
// Registered via @EnableConfigurationProperties in JwtConfig.
@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, long expirationMinutes) {
}
