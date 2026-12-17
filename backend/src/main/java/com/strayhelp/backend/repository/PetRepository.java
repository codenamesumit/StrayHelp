package com.strayhelp.backend.repository;

import com.strayhelp.backend.model.Pet;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.util.UUID;

// Spring Data generates the implementation of this interface at runtime — no code needed here.
// JpaSpecificationExecutor<Pet> adds findAll(Specification, Pageable) and friends:
// it lets the service build a WHERE clause dynamically (only the filters the
// client actually sent) instead of writing one query method per combination.
public interface PetRepository extends JpaRepository<Pet, UUID>, JpaSpecificationExecutor<Pet> {
}
