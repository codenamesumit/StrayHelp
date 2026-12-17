package com.strayhelp.backend.controller;

import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetRequest;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.dto.PetStatusRequest;
import com.strayhelp.backend.model.PetStatus;
import com.strayhelp.backend.service.PetService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/api/pets")
@RequiredArgsConstructor
public class PetController {

    private final PetService petService;

    @PostMapping
    // @Valid triggers the validation rules declared on PetRequest's fields;
    // @RequestBody converts the incoming JSON body into a PetRequest object.
    public ResponseEntity<PetResponse> create(@Valid @RequestBody PetRequest request) {
        PetResponse created = petService.create(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(created);
    }

    @GetMapping
    // GET /api/pets?status=REPORTED&species=dog&location=pune&page=0&size=10
    // @RequestParam binds a query-string parameter to a method argument.
    //   required = false -> parameter may be omitted (arrives as null)
    //   defaultValue     -> used when the parameter is omitted
    // Spring converts "REPORTED" to the PetStatus enum and "0" to int for us;
    // a value it can't convert (status=FOO, page=abc) throws
    // MethodArgumentTypeMismatchException -> 400 via GlobalExceptionHandler.
    // @Min(0) on page is checked by Spring MVC's built-in method validation;
    // page=-1 throws HandlerMethodValidationException -> also 400.
    public PageResponse<PetResponse> search(
            @RequestParam(required = false) PetStatus status,
            @RequestParam(required = false) String species,
            @RequestParam(required = false) String location,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "10") int size) {
        return petService.search(status, species, location, page, size);
    }

    @GetMapping("/{id}")
    // @PathVariable pulls the {id} segment out of the URL and binds it to this parameter.
    public PetResponse getById(@PathVariable UUID id) {
        return petService.getById(id);
    }

    @PutMapping("/{id}")
    // Same @Valid/@RequestBody/@PathVariable pattern as create()/getById();
    // an invalid body still yields 400, an unknown id still yields 404
    // (via PetNotFoundException + GlobalExceptionHandler) with no new wiring.
    public PetResponse updatePet(@PathVariable UUID id, @Valid @RequestBody PetRequest request) {
        return petService.updatePet(id, request);
    }

    @PatchMapping("/{id}/status")
    // PATCH = partial update. Only the status changes, so the body is the
    // tiny PetStatusRequest ({"status": "VERIFIED"}) instead of a full PetRequest.
    public PetResponse updateStatus(@PathVariable UUID id, @Valid @RequestBody PetStatusRequest request) {
        return petService.updateStatus(id, request.getStatus());
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deletePet(@PathVariable UUID id) {
        petService.deletePet(id);
        return ResponseEntity.noContent().build();
    }
}
