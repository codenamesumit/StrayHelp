package com.strayhelp.backend.repository;

import com.strayhelp.backend.model.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

// "Derived queries": Spring Data reads the method NAME and writes the query.
//   existsByEmail(e) -> SELECT 1 ... WHERE email = ? LIMIT 1 (returns boolean)
//   findByEmail(e)   -> SELECT * ... WHERE email = ?        (Optional: may be empty)
// Callers must pass an already-normalised (trimmed, lowercase) email.
public interface UserRepository extends JpaRepository<User, UUID> {

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);   // used by login in Phase 4
}
