package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetRequest;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.exception.PetNotFoundException;
import com.strayhelp.backend.model.Pet;
import com.strayhelp.backend.model.PetStatus;
import com.strayhelp.backend.repository.PetRepository;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

// @Service marks this as a Spring-managed bean in the service layer
// (business logic sits here, between the controller and the repository).
@Service
// @RequiredArgsConstructor (Lombok) generates a constructor with one
// parameter per "final" field below. Spring sees that single constructor
// and automatically injects the PetRepository bean into it — this is
// "constructor injection", the recommended alternative to @Autowired
// on a field, because it makes dependencies explicit and the class
// easy to unit test (just call `new PetService(mockRepository)`).
@RequiredArgsConstructor
public class PetService {

    // Upper bound on page size so a client can't ask for size=1000000 and
    // pull the whole table in one request.
    static final int MAX_PAGE_SIZE = 50;

    private final PetRepository petRepository;

    public PetResponse create(PetRequest request) {
        Pet pet = new Pet();
        pet.setName(request.getName());
        pet.setSpecies(request.getSpecies());
        pet.setBreed(request.getBreed());
        pet.setAge(request.getAge());
        pet.setGender(request.getGender());
        pet.setSize(request.getSize());
        pet.setDescription(request.getDescription());
        pet.setLocation(request.getLocation());
        pet.setContactPhone(request.getContactPhone());

        // Status is never accepted from the client — it's a server-owned
        // lifecycle field. Every pet starts out as an unverified report;
        // moving it to LISTED/ADOPTED/etc. is a separate, deliberate action.
        pet.setStatus(PetStatus.REPORTED);

        // id, createdAt, updatedAt are left unset here on purpose:
        // @GeneratedValue and Hibernate's @CreationTimestamp/@UpdateTimestamp
        // fill them in during this save() call.
        Pet saved = petRepository.save(pet);

        return toResponse(saved);
    }

    // Every filter is optional: a null/blank value simply means "don't filter
    // on this". page must already be >= 0 (the controller validates that).
    public PageResponse<PetResponse> search(PetStatus status, String species, String location,
                                            int page, int size) {
        // Clamp size into [1, MAX_PAGE_SIZE] instead of rejecting it — a
        // too-large size is a harmless mistake, so we quietly cap it.
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));

        // PageRequest = "which page, how big, in what order". Newest first.
        Pageable pageable = PageRequest.of(page, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        // findAll(spec, pageable) runs two queries: one SELECT ... LIMIT/OFFSET
        // for this page's rows, and one SELECT COUNT(*) for totalElements.
        Page<Pet> result = petRepository.findAll(buildFilter(status, species, location), pageable);

        // Page.map() converts each Pet to a PetResponse while keeping the
        // paging numbers; PageResponse.from() then copies them into our DTO.
        return PageResponse.from(result.map(this::toResponse));
    }

    public PetResponse getById(UUID id) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new PetNotFoundException("Pet not found: " + id));

        return toResponse(pet);
    }

    @Transactional
    // @Transactional opens one database transaction around this method. Because
    // `pet` below is loaded inside that same transaction, Hibernate treats it as
    // a "managed" entity and watches it for changes ("dirty checking"): when the
    // transaction commits, Hibernate compares the entity's current field values
    // against the ones it loaded and issues an UPDATE for whatever changed.
    //
    // So why call saveAndFlush() at the end anyway? Timing. Without it, the
    // UPDATE only runs at commit — AFTER this method has already built the
    // response — so @UpdateTimestamp hasn't fired yet and the client would get
    // the OLD updatedAt. flush() forces the pending UPDATE to run right now,
    // inside the transaction; Hibernate sets updatedAt on the entity as part
    // of it, so toResponse() sees the fresh value. (If the transaction later
    // rolled back, the flushed UPDATE would be rolled back too.)
    public PetResponse updatePet(UUID id, PetRequest request) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new PetNotFoundException("Pet not found: " + id));

        // Only the client-editable fields are copied over; id, status, and
        // createdAt are server-owned and must survive an update untouched.
        pet.setName(request.getName());
        pet.setSpecies(request.getSpecies());
        pet.setBreed(request.getBreed());
        pet.setAge(request.getAge());
        pet.setGender(request.getGender());
        pet.setSize(request.getSize());
        pet.setDescription(request.getDescription());
        pet.setLocation(request.getLocation());
        pet.setContactPhone(request.getContactPhone());

        // Flush now so updatedAt in the response is the new timestamp (see above).
        Pet saved = petRepository.saveAndFlush(pet);

        return toResponse(saved);
    }

    @Transactional
    // Same load-modify-saveAndFlush pattern as updatePet(), but only the
    // status field changes. Phase 5 will add "only ADMIN can set
    // VERIFIED/CLOSED" here; for now any caller may set any status.
    public PetResponse updateStatus(UUID id, PetStatus status) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new PetNotFoundException("Pet not found: " + id));

        pet.setStatus(status);

        // Flush now so updatedAt in the response is the new timestamp.
        Pet saved = petRepository.saveAndFlush(pet);

        return toResponse(saved);
    }

    @Transactional
    // We load the pet first instead of calling petRepository.deleteById(id)
    // directly: deleteById() on an unknown id completes silently (no row to
    // delete, no error), which would make the controller return 204 for an
    // id that never existed. Loading it through the same findById()
    // .orElseThrow(PetNotFoundException) lookup as the other methods means
    // an unknown id correctly surfaces as 404 instead of a false success.
    public void deletePet(UUID id) {
        Pet pet = petRepository.findById(id)
                .orElseThrow(() -> new PetNotFoundException("Pet not found: " + id));

        petRepository.delete(pet);
    }

    // A Specification is a reusable piece of a WHERE clause, written with the
    // JPA Criteria API instead of a SQL string. The lambda receives:
    //   root  -> the Pet being queried (root.get("species") = the species column)
    //   query -> the overall query (unused here)
    //   cb    -> CriteriaBuilder, a factory for conditions (equal, like, and, ...)
    // We collect only the conditions for filters the client actually sent and
    // AND them together; with no filters, cb.and() of nothing = "match all".
    // Values are bound as parameters by Hibernate, so this is SQL-injection safe.
    private Specification<Pet> buildFilter(PetStatus status, String species, String location) {
        return (root, query, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            if (status != null) {
                predicates.add(cb.equal(root.get("status"), status));
            }

            if (species != null && !species.isBlank()) {
                // Exact match, case-insensitive: lower(species) = 'dog'
                predicates.add(cb.equal(
                        cb.lower(root.get("species")),
                        species.trim().toLowerCase(Locale.ROOT)));
            }

            if (location != null && !location.isBlank()) {
                // "Contains", case-insensitive: lower(location) LIKE '%pune%'
                predicates.add(cb.like(
                        cb.lower(root.get("location")),
                        "%" + location.trim().toLowerCase(Locale.ROOT) + "%"));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }

    // Entity -> DTO mapping is pulled into one private helper so all three
    // public methods stay in sync automatically if a field is ever added -
    // without this, each method would need its own copy-pasted mapping,
    // and it would be easy to update one and forget the others.
    private PetResponse toResponse(Pet pet) {
        PetResponse response = new PetResponse();
        response.setId(pet.getId());
        response.setName(pet.getName());
        response.setSpecies(pet.getSpecies());
        response.setBreed(pet.getBreed());
        response.setAge(pet.getAge());
        response.setGender(pet.getGender());
        response.setSize(pet.getSize());
        response.setDescription(pet.getDescription());
        response.setLocation(pet.getLocation());
        response.setContactPhone(pet.getContactPhone());
        response.setStatus(pet.getStatus());
        response.setImageUrl(pet.getImageUrl());
        response.setCreatedAt(pet.getCreatedAt());
        response.setUpdatedAt(pet.getUpdatedAt());
        return response;
    }
}
