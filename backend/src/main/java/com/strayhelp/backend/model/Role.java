package com.strayhelp.backend.model;

public enum Role {
    USER,    // default for every self-registered account
    ADMIN    // moderation rights (Phase 5); granted manually, never via register
}
