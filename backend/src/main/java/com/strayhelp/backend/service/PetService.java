package com.strayhelp.backend.service;

import com.strayhelp.backend.dto.PageResponse;
import com.strayhelp.backend.dto.PetRequest;
import com.strayhelp.backend.dto.PetResponse;
import com.strayhelp.backend.dto.ReporterResponse;
import com.strayhelp.backend.exception.PetNotFoundException;
import com.strayhelp.backend.model.Pet;
import com.strayhelp.backend.model.PetStatus;
import com.strayhelp.backend.model.User;
import com.strayhelp.backend.repository.PetRepository;
import com.strayhelp.backend.repository.UserRepository;
import com.strayhelp.backend.security.CurrentUser;
import jakarta.persistence.criteria.Predicate;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;

// @Service marks this as a Spring-managed bean in the service layer
// (business logic sits here, between the controller and the repository).
@Service
// @RequiredArgsConstructor (Lombok) generates a constructor with one
// parameter per "final" field below. Spring sees that single constructor
// and automatically injects the repository beans into it — this is
// "constructor injection", the recommended alternative to @Autowired
// on a field, because it makes dependencies explicit and the class
// easy to unit test (just call `new PetService(mockRepository)`).
@RequiredArgsConstructor
public class PetService {

    // Upper bound on page size so a client can't ask for size=1000000 and
    // pull the whole table in one request.
    static final int MAX_PAGE_SIZE = 50;

    // Statuses only an ADMIN may set: they mean "a moderator checked this"
    // (VERIFIED) or "this listing is finished/removed" (CLOSED).
    static final Set<PetStatus> ADMIN_ONLY_STATUSES = Set.of(PetStatus.VERIFIED, PetStatus.CLOSED);

    private final PetRepository petRepository;
    private final UserRepository userRepository;

    // AUTHORIZATION lives here, in the service, not only in controllers or
    // SecurityConfig: SecurityConfig only knows "is there a valid token?",
    // while "is this YOUR pet?" needs the pet's data. Keeping the rule next
    // to the data also protects any future caller of these methods
    // (another controller, a scheduled job) - not just today's endpoints.

    @Transactional
    // @Transactional also keeps the session open while toResponse() reads
    // the reporter's name from the lazy User proxy (open-in-view is false).
    public PetResponse create(PetRequest request, CurrentUser caller) {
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

        // The reporter is ALWAYS the logged-in caller, taken from the verified
        // JWT - PetRequest has no reportedBy field, so a client can't post
        // "as" someone else. getReferenceById() returns a lazy proxy holding
        // just the id, without a SELECT: we only need the foreign key value.
        pet.setReportedBy(userRepository.getReferenceById(caller.id()));

        // id, createdAt, updatedAt are left unset here on purpose: Hibernate
        // fills them in. The id is generated as soon as the pet is persisted,
        // but @CreationTimestamp/@UpdateTimestamp are only set when the INSERT
        // actually runs. With plain save() that INSERT waits until the
        // transaction commits - AFTER toResponse() below - so the response
        // would show createdAt/updatedAt as null even though the database row
        // has them. saveAndFlush() runs the INSERT right now (same reason as
        // in updatePet()), so the timestamps are populated before mapping.
        Pet saved = petRepository.saveAndFlush(pet);

        return toResponse(saved);
    }

    // Every filter is optional: a null/blank value simply means "don't filter
    // on this". page must already be >= 0 (the controller validates that).
    // readOnly = true: no writes here, so Hibernate can skip dirty checking.
    @Transactional(readOnly = true)
    public PageResponse<PetResponse> search(PetStatus status, String species, String location,
                                            int page, int size) {
        return findPage(buildFilter(status, species, location), page, size);
    }

    // GET /api/pets/mine: the caller's own pets, same paging and order.
    @Transactional(readOnly = true)
    public PageResponse<PetResponse> findMine(CurrentUser caller, int page, int size) {
        // WHERE reported_by_id = :callerId  (comparing the FK column only,
        // so no join to app_user is needed for the filter itself)
        Specification<Pet> mine = (root, query, cb) ->
                cb.equal(root.get("reportedBy").get("id"), caller.id());
        return findPage(mine, page, size);
    }

    @Transactional(readOnly = true)
    public PetResponse getById(UUID id) {
        return toResponse(findPet(id));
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
    public PetResponse updatePet(UUID id, PetRequest request, CurrentUser caller) {
        Pet pet = findPet(id);
        requireOwnerOrAdmin(pet, caller);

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
    // status field changes. Two rules:
    //   VERIFIED / CLOSED -> ADMIN only (even the owner can't verify their own report)
    //   anything else     -> owner or ADMIN
    public PetResponse updateStatus(UUID id, PetStatus status, CurrentUser caller) {
        Pet pet = findPet(id);

        if (ADMIN_ONLY_STATUSES.contains(status)) {
            requireAdmin(caller);
        } else {
            requireOwnerOrAdmin(pet, caller);
        }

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
    public void deletePet(UUID id, CurrentUser caller) {
        Pet pet = findPet(id);
        requireOwnerOrAdmin(pet, caller);

        petRepository.delete(pet);
    }

    // Shared by search() and findMine().
    private PageResponse<PetResponse> findPage(Specification<Pet> spec, int page, int size) {
        // Clamp size into [1, MAX_PAGE_SIZE] instead of rejecting it — a
        // too-large size is a harmless mistake, so we quietly cap it.
        int safeSize = Math.max(1, Math.min(size, MAX_PAGE_SIZE));

        // PageRequest = "which page, how big, in what order". Newest first.
        Pageable pageable = PageRequest.of(page, safeSize, Sort.by(Sort.Direction.DESC, "createdAt"));

        // findAll(spec, pageable) runs two queries: one SELECT ... LIMIT/OFFSET
        // for this page's rows (with the reporter joined in, see PetRepository),
        // and one SELECT COUNT(*) for totalElements.
        Page<Pet> result = petRepository.findAll(spec, pageable);

        // Page.map() converts each Pet to a PetResponse while keeping the
        // paging numbers; PageResponse.from() then copies them into our DTO.
        return PageResponse.from(result.map(this::toResponse));
    }

    private Pet findPet(UUID id) {
        return petRepository.findById(id)
                .orElseThrow(() -> new PetNotFoundException("Pet not found: " + id));
    }

    // Owner = the user in reportedBy. Pets with no reporter (created before
    // Phase 5) have no owner, so only an ADMIN can change them.
    // owner.getId() on a lazy proxy does NOT hit the database: the proxy
    // already knows its own id.
    private void requireOwnerOrAdmin(Pet pet, CurrentUser caller) {
        if (caller.admin()) {
            return;
        }
        User owner = pet.getReportedBy();
        if (owner != null && owner.getId().equals(caller.id())) {
            return;
        }
        // Spring Security's AccessDeniedException -> 403 {"error":"Access denied"}
        // via GlobalExceptionHandler.
        throw new AccessDeniedException("Access denied");
    }

    private void requireAdmin(CurrentUser caller) {
        if (!caller.admin()) {
            throw new AccessDeniedException("Access denied");
        }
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
        // Only {id, name} of the reporter - never email/phone. Reading the
        // name may load the lazy User, which is why every caller of
        // toResponse() runs inside a @Transactional method.
        response.setReportedBy(pet.getReportedBy() == null ? null : ReporterResponse.from(pet.getReportedBy()));
        return response;
    }
}
