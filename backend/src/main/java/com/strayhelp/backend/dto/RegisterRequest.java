package com.strayhelp.backend.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

// Body for POST /api/auth/register.
// Deliberately has NO "role" field: even if a client sends "role": "ADMIN",
// Jackson has nowhere to put it, so it is silently ignored.
@Getter
@Setter
public class RegisterRequest {

    @NotBlank
    @Size(max = 100)
    private String name;

    @NotBlank
    @Email                       // basic format check: something@something
    private String email;

    // max = 72 because BCrypt only uses the first 72 BYTES of a password;
    // anything longer would be silently truncated, so we reject it instead.
    @NotBlank
    @Size(min = 8, max = 72)
    private String password;

    // Optional. @Pattern ignores null, so omitting phone is fine;
    // if present it must be 10-15 digits with an optional leading "+".
    @Pattern(regexp = "^\\+?[0-9]{10,15}$", message = "must be 10-15 digits, optionally starting with +")
    private String phone;
}
