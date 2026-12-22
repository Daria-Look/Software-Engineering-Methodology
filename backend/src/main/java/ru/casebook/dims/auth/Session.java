package ru.casebook.dims.auth;

import jakarta.persistence.*;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "sessions")
class Session {
    @Id
    private UUID id;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private UserAccount user;
    private Instant expiresAt;

    protected Session() {}

    Session(UserAccount user, Instant expiresAt) {
        this.user = user;
        this.expiresAt = expiresAt;
    }

    @PrePersist
    void generateId() { id = UUID.randomUUID(); }

    UUID id() { return id; }
    UserAccount user() { return user; }
    Instant expiresAt() { return expiresAt; }
}
