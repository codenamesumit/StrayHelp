package com.strayhelp.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
// "user" is a reserved word in Postgres (SELECT * FROM user returns the
// current DB role, not a table), so the table gets a different name.
// The unique constraint is declared here WITH AN EXPLICIT NAME (instead of
// @Column(unique = true), which gets a random Hibernate-generated name) so
// GlobalExceptionHandler can recognise exactly this constraint when the
// database rejects a duplicate email.
@Table(
        name = "app_user",
        uniqueConstraints = @UniqueConstraint(name = User.EMAIL_UNIQUE_CONSTRAINT, columnNames = "email")
)
@Getter
@Setter
@NoArgsConstructor
public class User {

    public static final String EMAIL_UNIQUE_CONSTRAINT = "uk_app_user_email";

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    // nullable = false -> NOT NULL column in the generated DDL.
    // (Bean Validation lives on RegisterRequest; the entity only states
    // what the database must enforce.)
    @Column(nullable = false)
    private String name;

    @Column(nullable = false)
    private String email;          // always stored trimmed + lowercase

    // The BCrypt hash ("$2a$10$..."), NEVER the plain password.
    // No DTO ever exposes this field.
    @Column(nullable = false)
    private String passwordHash;

    private String phone;          // nullable

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role;

    @CreationTimestamp
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    private Instant updatedAt;
}
