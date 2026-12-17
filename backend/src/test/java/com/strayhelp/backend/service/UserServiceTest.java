package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.RegisterRequest;
import com.strayhelp.backend.dto.UserResponse;
import com.strayhelp.backend.exception.EmailAlreadyExistsException;
import com.strayhelp.backend.model.Role;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    // A REAL encoder, not a mock: it's fast enough, and lets the test prove
    // the stored value is a genuine BCrypt hash of the password.
    // Strength 4 (the minimum) keeps the test quick; production uses 10.
    private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder(4);

    private UserService userService;

    @BeforeEach
    void setUp() {
        // Built by hand because @InjectMocks only injects @Mock fields,
        // and the encoder here is a real object.
        userService = new UserService(userRepository, passwordEncoder);
    }

    @Test
    void register_hashesPassword_setsRoleUser_andLowercasesEmail() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(false);
        when(userRepository.saveAndFlush(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userService.register(request("  Asha@Example.COM "));

        // Capture the entity actually handed to the repository.
        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).saveAndFlush(captor.capture());
        User saved = captor.getValue();

        assertThat(saved.getEmail()).isEqualTo("asha@example.com");
        assertThat(saved.getRole()).isEqualTo(Role.USER);
        assertThat(saved.getPasswordHash())
                .isNotEqualTo("supersecret123")
                .startsWith("$2");                     // BCrypt hash prefix
        assertThat(passwordEncoder.matches("supersecret123", saved.getPasswordHash())).isTrue();

        assertThat(response.getEmail()).isEqualTo("asha@example.com");
        assertThat(response.getRole()).isEqualTo(Role.USER);
    }

    @Test
    void register_duplicateEmail_throws_andSavesNothing() {
        when(userRepository.existsByEmail("asha@example.com")).thenReturn(true);

        assertThatThrownBy(() -> userService.register(request("ASHA@example.com")))
                .isInstanceOf(EmailAlreadyExistsException.class);

        verify(userRepository, never()).saveAndFlush(any(User.class));
    }

    private RegisterRequest request(String email) {
        RegisterRequest request = new RegisterRequest();
        request.setName("Asha");
        request.setEmail(email);
        request.setPassword("supersecret123");
        request.setPhone("+919876543210");
        return request;
    }
}
