package com.strayhelp.backend.exception;

// Thrown by AuthService.login for an unknown email OR a wrong password -
// deliberately one exception with one message for both cases.
// Mapped to HTTP 401 by GlobalExceptionHandler.
public class InvalidCredentialsException extends RuntimeException {

    public InvalidCredentialsException() {
        super("Invalid email or password");
    }
}
