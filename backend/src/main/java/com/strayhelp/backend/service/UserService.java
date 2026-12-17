package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.RegisterRequest;
import com.strayhelp.backend.dto.UserResponse;
import com.strayhelp.backend.exception.EmailAlreadyExistsException;
import com.strayhelp.backend.model.Role;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Locale;

@Service
@RequiredArgsConstructor
public class UserService {

    private final UserRepository userRepository;
    private final BCryptPasswordEncoder passwordEncoder;   // bean from PasswordConfig

    @Transactional
    public UserResponse register(RegisterRequest request) {
        // Normalise first so "Asha@Mail.com " and "asha@mail.com" are the
        // same account - both for the duplicate check and for what we store.
        String email = request.getEmail().trim().toLowerCase(Locale.ROOT);

        // Friendly fast-path check. It is NOT race-proof on its own: two
        // simultaneous requests can both pass it. The unique constraint on
        // the email column is the real guarantee; GlobalExceptionHandler maps
        // that DataIntegrityViolationException to 409 as well.
        if (userRepository.existsByEmail(email)) {
            throw new EmailAlreadyExistsException(email);
        }

        User user = new User();
        user.setName(request.getName().trim());
        user.setEmail(email);
        // Only the hash is stored; the plain password is never persisted or logged.
        user.setPasswordHash(passwordEncoder.encode(request.getPassword()));
        user.setPhone(request.getPhone());
        // Role is ALWAYS USER for self-registration - never taken from the
        // request, otherwise anyone could register themselves as ADMIN.
        user.setRole(Role.USER);

        // saveAndFlush (not save) runs the INSERT now, so a duplicate-email
        // race fails inside this call and createdAt is populated for the response.
        User saved = userRepository.saveAndFlush(user);

        return toResponse(saved);
    }

    private UserResponse toResponse(User user) {
        UserResponse response = new UserResponse();
        response.setId(user.getId());
        response.setName(user.getName());
        response.setEmail(user.getEmail());
        response.setPhone(user.getPhone());
        response.setRole(user.getRole());
        response.setCreatedAt(user.getCreatedAt());
        return response;
    }
}
