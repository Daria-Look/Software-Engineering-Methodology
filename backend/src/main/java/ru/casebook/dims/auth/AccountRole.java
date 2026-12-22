package ru.casebook.dims.auth;

import jakarta.persistence.*;

@Entity
@Table(name = "roles")
class AccountRole {
    @Id
    private Long id;

    @Enumerated(EnumType.STRING)
    private Role name;

    Role name() { return name; }
}
