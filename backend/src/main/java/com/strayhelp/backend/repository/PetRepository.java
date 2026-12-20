package com.strayhelp.backend.repository;

import com.strayhelp.backend.model.Pet;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.Optional;
import java.util.UUID;

// Spring Data generates the implementation of this interface at runtime — no code needed here.
// JpaSpecificationExecutor<Pet> adds findAll(Specification, Pageable) and friends:
// it lets the service build a WHERE clause dynamically (only the filters the
// client actually sent) instead of writing one query method per combination.
public interface PetRepository extends JpaRepository<Pet, UUID>, JpaSpecificationExecutor<Pet> {

    // Redeclared only to add @EntityGraph. reportedBy is LAZY, so listing
    // 50 pets and reading each reporter's name would otherwise fire 1 query
    // for the page + up to 50 more (the "N+1 problem"). The entity graph makes
    // Hibernate fetch the reporter in the SAME query with a LEFT JOIN.
    // (Spring Data applies it to the page query only, not the COUNT query.)
    @Override
    @EntityGraph(attributePaths = "reportedBy")
    Page<Pet> findAll(Specification<Pet> spec, Pageable pageable);

    // Same idea for single lookups (get, update, status, delete).
    @Override
    @EntityGraph(attributePaths = "reportedBy")
    Optional<Pet> findById(UUID id);
}
