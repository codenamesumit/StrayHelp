package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.LoginRequest;
import com.strayhelp.backend.dto.LoginResponse;
import com.strayhelp.backend.dto.UserResponse;
import com.strayhelp.backend.exception.InvalidCredentialsException;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.UserRepository;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;
import java.util.Optional;

@Service
public class AuthService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    // A real BCrypt hash of a throwaway value, computed once at startup.
    // Used to make "unknown email" take as long as "wrong password" (see login).
    private final String dummyHash;

    // Explicit constructor (instead of @RequiredArgsConstructor) because we
    // also compute dummyHash here. Spring still injects the three beans.
    public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.dummyHash = passwordEncoder.encode("timing-equaliser-not-a-real-password");
    }

    // readOnly = true: a hint that this transaction only reads, letting
    // Hibernate skip dirty checking.
    @Transactional(readOnly = true)
    public LoginResponse login(LoginRequest request) {
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);
        Optional<User> user = userRepository.findByEmail(email);

        if (user.isEmpty()) {
            // Still run one BCrypt check (~100 ms) against a dummy hash.
            // Otherwise unknown emails would answer noticeably faster than
            // wrong passwords, and an attacker could time responses to find
            // out which emails are registered.
            passwordEncoder.matches(request.getPassword(), dummyHash);
            throw new InvalidCredentialsException();
        }

        // matches() re-hashes the raw password with the salt stored inside
        // the hash and compares - the stored hash is never "decrypted".
        if (!passwordEncoder.matches(request.getPassword(), user.get().getPasswordHash())) {
            // Same exception, same message as above: never reveal which part was wrong.
            throw new InvalidCredentialsException();
        }

        String token = jwtService.generateToken(user.get());

        LoginResponse response = new LoginResponse();
        response.setToken(token);
        response.setTokenType("Bearer");
        response.setExpiresIn(jwtService.expiresInSeconds());
        response.setUser(UserResponse.from(user.get()));
        return response;
    }
}
