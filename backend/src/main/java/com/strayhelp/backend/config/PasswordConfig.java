package com.strayhelp.backend.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

// @Configuration marks a class that declares beans; each @Bean method's
// return value becomes a Spring-managed singleton that can be injected
// anywhere (here: into UserService's constructor).
@Configuration
public class PasswordConfig {

    // BCrypt is a slow, salted hash designed for passwords: each call to
    // encode() picks a random salt, so the same password hashes differently
    // every time, and checking is done with matches(raw, hash).
    // Default strength (cost factor) is 10.
    @Bean
    public BCryptPasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
