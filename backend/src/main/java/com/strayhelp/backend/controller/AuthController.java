package com.strayhelp.backend.controller;

import com.strayhelp.backend.dto.LoginRequest;
import com.strayhelp.backend.dto.LoginResponse;
import com.strayhelp.backend.dto.RegisterRequest;
import com.strayhelp.backend.dto.UserResponse;
import com.strayhelp.backend.service.AuthService;
import com.strayhelp.backend.service.UserService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

// /api/auth/** holds account endpoints. Both are public (see SecurityConfig).
@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final UserService userService;
    private final AuthService authService;

    @PostMapping("/register")
    // 201 Created (not 200) because a new resource - the user - was created.
    public ResponseEntity<UserResponse> register(@Valid @RequestBody RegisterRequest request) {
        UserResponse created = userService.register(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @PostMapping("/login")
    // 200 + token on success. Wrong email or password -> InvalidCredentialsException
    // -> 401 via GlobalExceptionHandler.
    public LoginResponse login(@Valid @RequestBody LoginRequest request) {
        return authService.login(request);
    }
}
