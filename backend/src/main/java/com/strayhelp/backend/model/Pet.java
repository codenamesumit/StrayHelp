package com.strayhelp.backend.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GenerationType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Getter
@Setter
@NoArgsConstructor
public class Pet {

    @Id
    // generates the primary key value (a UUID) automatically before insert
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String name;

    @NotBlank
    private String species;

    private String breed;

    private Integer age;

    @NotNull
    // stores the enum name (e.g. "MALE") as a string column instead of its ordinal
    @Enumerated(EnumType.STRING)
    private Gender gender;

    @NotNull
    @Enumerated(EnumType.STRING)
    private PetSize size;

    @NotBlank
    @Column(length = 2000)
    private String description;

    @NotBlank
    private String location;

    @NotBlank
    private String contactPhone;

    @NotNull
    @Enumerated(EnumType.STRING)
    private PetStatus status;

    private String imageUrl;

    // Who reported/posted this pet. Many pets -> one user, so @ManyToOne;
    // in the database it's a foreign-key column reported_by_id -> app_user.id.
    //
    // fetch = LAZY: loading a Pet does NOT load its User. Hibernate puts a
    // placeholder "proxy" here and only queries app_user when a field other
    // than the id is first read. Because open-in-view is false, that read must
    // happen inside a @Transactional method, or it throws
    // LazyInitializationException.
    //
    // Nullable on purpose: pets created before Phase 5 have no reporter.
    // Set only by the server from the JWT, never from the request body.
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "reported_by_id")
    private User reportedBy;

    @CreationTimestamp
    // Hibernate sets this to the current time on insert; never changes after
    @Column(updatable = false)
    private Instant createdAt;

    @UpdateTimestamp
    // Hibernate refreshes this to the current time on every update
    private Instant updatedAt;
}
