package com.strayhelp.backend.exception;

// Thrown by UserService.register when the email is already taken;
// translated to HTTP 409 Conflict by GlobalExceptionHandler.
public class EmailAlreadyExistsException extends RuntimeException {

    public EmailAlreadyExistsException(String email) {
        super("Email already registered: " + email);
    }
}
