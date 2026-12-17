package com.strayhelp.backend.dto;

import com.strayhelp.backend.model.PetStatus;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

// Body for PATCH /api/pets/{id}/status, e.g. {"status": "VERIFIED"}.
// A separate DTO (instead of reusing PetRequest) keeps status changes a
// deliberate, single-purpose action: the PUT body can never touch status,
// and this body can never touch anything else.
@Getter
@Setter
public class PetStatusRequest {

    // @NotNull: a missing/null status -> MethodArgumentNotValidException -> 400.
    // An unknown value like "FOO" never reaches here: Jackson fails to convert
    // it to the enum first and Spring throws HttpMessageNotReadableException
    // (also mapped to 400 in GlobalExceptionHandler).
    @NotNull
    private PetStatus status;
}
