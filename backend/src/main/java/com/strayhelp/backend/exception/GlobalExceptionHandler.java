package com.strayhelp.backend.exception;

import com.strayhelp.backend.model.User;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.context.MessageSourceResolvable;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.validation.FieldError;
import org.springframework.validation.method.ParameterValidationResult;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.HandlerMethodValidationException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.exc.InvalidFormatException;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.stream.Collectors;

// @RestControllerAdvice is a global catch-all across all controllers; this
// maps PetNotFoundException to HTTP 404 instead of the default 500, keeping
// HTTP concerns out of the service layer.
@RestControllerAdvice
public class GlobalExceptionHandler {

    @ExceptionHandler(PetNotFoundException.class)
    public ResponseEntity<String> handleNotFound(PetNotFoundException ex) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ex.getMessage());
    }

    // 401 Unauthorized for a failed login. The message is the same fixed
    // text for unknown email and wrong password.
    @ExceptionHandler(InvalidCredentialsException.class)
    public ResponseEntity<Map<String, String>> handleInvalidCredentials(InvalidCredentialsException ex) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("error", ex.getMessage()));
    }

    // 403 Forbidden: logged in, but not allowed (e.g. editing someone else's
    // pet). Thrown by PetService. Handled explicitly so it can never end up
    // as a 500 if a catch-all handler is added here later, and so the body
    // matches SecurityConfig's 403 JSON exactly.
    @ExceptionHandler(AccessDeniedException.class)
    public ResponseEntity<Map<String, String>> handleAccessDenied(AccessDeniedException ex) {
        return ResponseEntity.status(HttpStatus.FORBIDDEN).body(Map.of("error", "Access denied"));
    }

    // 409 Conflict = the request is valid but clashes with existing data.
    @ExceptionHandler(EmailAlreadyExistsException.class)
    public ResponseEntity<Map<String, String>> handleEmailExists(EmailAlreadyExistsException ex) {
        return emailConflict();
    }

    // Safety net for the race UserService's existsByEmail() check can't catch:
    // two registrations with the same email at the same moment. The second
    // INSERT violates the uk_app_user_email unique constraint, Hibernate
    // throws its ConstraintViolationException, and Spring wraps it in
    // DataIntegrityViolationException. We only turn THAT constraint into a
    // 409; any other integrity error is a real bug, so we rethrow it and
    // Spring answers 500 as usual.
    @ExceptionHandler(DataIntegrityViolationException.class)
    public ResponseEntity<Map<String, String>> handleDataIntegrity(DataIntegrityViolationException ex) {
        if (isEmailUniqueViolation(ex)) {
            return emailConflict();
        }
        throw ex;
    }

    // Spring throws MethodArgumentNotValidException when an @Valid
    // @RequestBody argument (our PetRequest) fails its Bean Validation
    // constraints (@NotBlank, @NotNull, etc.) before the controller method
    // ever runs. It carries a BindingResult with one FieldError per failed
    // constraint; we flatten that into a simple field -> message map (first
    // message wins if a field has more than one violation) so callers get
    // a response like {"species": "must not be blank"} instead of having to
    // parse Spring's default, more verbose error structure.
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<Map<String, String>> handleValidation(MethodArgumentNotValidException ex) {
        Map<String, String> errors = new LinkedHashMap<>();

        for (FieldError fieldError : ex.getBindingResult().getFieldErrors()) {
            errors.putIfAbsent(fieldError.getField(), fieldError.getDefaultMessage());
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    // Spring throws HttpMessageNotReadableException when the request body
    // can't be turned into the DTO at all: broken JSON ({"status": }), an
    // empty body, or a value Jackson can't convert, e.g. {"status": "FOO"}
    // for an enum field. Without this handler the client gets Spring's
    // generic 400 with no hint of what was wrong.
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<Map<String, String>> handleUnreadableBody(HttpMessageNotReadableException ex) {
        String message = "Malformed JSON request body";

        // getMostSpecificCause() digs through the wrapped exceptions to the
        // root Jackson error. InvalidFormatException (Jackson 3 lives in the
        // tools.jackson.* package) means the JSON was valid but one value had
        // the wrong format - for enums we list the allowed values.
        if (ex.getMostSpecificCause() instanceof InvalidFormatException ife) {
            String field = ife.getPath().stream()
                    .map(JacksonException.Reference::getPropertyName)
                    .filter(name -> name != null)
                    .collect(Collectors.joining("."));
            message = "Invalid value '" + ife.getValue() + "' for field '" + field + "'"
                    + allowedValuesHint(ife.getTargetType());
        }

        return badRequest(message);
    }

    // Thrown when a path variable or query parameter can't be converted to
    // its Java type: /api/pets/not-a-uuid, ?status=FOO, ?page=abc.
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<Map<String, String>> handleTypeMismatch(MethodArgumentTypeMismatchException ex) {
        String message = "Invalid value '" + ex.getValue() + "' for parameter '" + ex.getName() + "'"
                + allowedValuesHint(ex.getRequiredType());
        return badRequest(message);
    }

    // Thrown when a constraint placed directly on a controller method
    // parameter fails, e.g. @Min(0) on "page" with ?page=-1. (Constraints
    // inside an @Valid @RequestBody DTO raise MethodArgumentNotValidException
    // instead - handled above.)
    @ExceptionHandler(HandlerMethodValidationException.class)
    public ResponseEntity<Map<String, String>> handleMethodValidation(HandlerMethodValidationException ex) {
        Map<String, String> errors = new LinkedHashMap<>();

        for (ParameterValidationResult result : ex.getParameterValidationResults()) {
            String param = result.getMethodParameter().getParameterName();
            for (MessageSourceResolvable error : result.getResolvableErrors()) {
                errors.putIfAbsent(param, error.getDefaultMessage());
            }
        }

        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(errors);
    }

    // Walks the "caused by" chain looking for Hibernate's
    // ConstraintViolationException and compares the constraint name.
    // Falls back to searching the message text, in case the driver
    // didn't report the name.
    private boolean isEmailUniqueViolation(DataIntegrityViolationException ex) {
        for (Throwable t = ex; t != null; t = t.getCause()) {
            if (t instanceof ConstraintViolationException cve
                    && User.EMAIL_UNIQUE_CONSTRAINT.equalsIgnoreCase(cve.getConstraintName())) {
                return true;
            }
        }
        String message = ex.getMostSpecificCause().getMessage();
        return message != null && message.toLowerCase().contains(User.EMAIL_UNIQUE_CONSTRAINT);
    }

    // Generic message on purpose - no need to echo the email back.
    private ResponseEntity<Map<String, String>> emailConflict() {
        return ResponseEntity.status(HttpStatus.CONFLICT).body(Map.of("error", "Email already registered"));
    }

    // For enum types, append " Allowed values: [A, B, C]" so the client
    // knows what to send instead; for anything else, add nothing.
    private String allowedValuesHint(Class<?> type) {
        if (type != null && type.isEnum()) {
            return ". Allowed values: " + Arrays.toString(type.getEnumConstants());
        }
        return "";
    }

    // Same {"error": "..."} shape for every single-message 400.
    private ResponseEntity<Map<String, String>> badRequest(String message) {
        return ResponseEntity.status(HttpStatus.BAD_REQUEST).body(Map.of("error", message));
    }
}
