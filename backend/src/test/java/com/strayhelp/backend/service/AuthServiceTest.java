package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.LoginRequest;
import com.strayhelp.backend.dto.LoginResponse;
import com.strayhelp.backend.exception.InvalidCredentialsException;
import com.strayhelp.backend.model.Role;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private UserRepository userRepository;

    // JwtService is mocked: these tests are about the login DECISION.
    // Real token signing is covered by JwtConfigTest.
    @Mock
    private JwtService jwtService;

    // Real BCrypt (strength 4 = fast) so matches() behaves for real.
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private AuthService authService;
    private User asha;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService);

        asha = new User();
        asha.setId(UUID.randomUUID());
        asha.setName("Asha");
        asha.setEmail("asha@example.com");
        asha.setPasswordHash(passwordEncoder.encode("supersecret123"));
        asha.setRole(Role.USER);
    }

    @Test
    void login_success_returnsBearerToken_andUser() {
        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.of(asha));
        when(jwtService.generateToken(asha)).thenReturn("signed.jwt.token");
        when(jwtService.expiresInSeconds()).thenReturn(3600L);

        // Mixed case + spaces: must be normalised before the lookup.
        LoginResponse response = authService.login(request("  ASHA@example.com ", "supersecret123"));

        assertThat(response.getToken()).isEqualTo("signed.jwt.token");
        assertThat(response.getTokenType()).isEqualTo("Bearer");
        assertThat(response.getExpiresIn()).isEqualTo(3600L);
        assertThat(response.getUser().getEmail()).isEqualTo("asha@example.com");
        assertThat(response.getUser().getRole()).isEqualTo(Role.USER);
    }

    @Test
    void login_wrongPassword_throwsInvalidCredentials() {
        when(userRepository.findByEmail("asha@example.com")).thenReturn(Optional.of(asha));

        assertThatThrownBy(() -> authService.login(request("asha@example.com", "wrong-password")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");

        verify(jwtService, never()).generateToken(any());
    }

    @Test
    void login_unknownEmail_throwsSameException() {
        when(userRepository.findByEmail("nobody@example.com")).thenReturn(Optional.empty());

        // Identical type AND message to the wrong-password case.
        assertThatThrownBy(() -> authService.login(request("nobody@example.com", "supersecret123")))
                .isInstanceOf(InvalidCredentialsException.class)
                .hasMessage("Invalid email or password");

        verify(jwtService, never()).generateToken(any());
    }

    private LoginRequest request(String email, String password) {
        LoginRequest request = new LoginRequest();
        request.setEmail(email);
        request.setPassword(password);
        return request;
    }
}
