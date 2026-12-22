package ru.casebook.dims.auth;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;

@Entity
@Table(name = "users")
public class UserAccount extends Versioned {
    public enum Status { ACTIVE, BLOCKED }

    @ManyToOne(optional = false)
    @JoinColumn(name = "role_id")
    private AccountRole accountRole;
    private String login;
    private String fullName;
    private String passwordHash;
    private String officeAddress;
    private String jobTitle;
    @Enumerated(EnumType.STRING)
    private Status status = Status.ACTIVE;
    private Instant createdAt;
    private Instant accessChangedAt;

    protected UserAccount() {}

    UserAccount(String login, String fullName, AccountRole role, String hash, Instant createdAt) {
        this.login = login;
        this.fullName = fullName;
        this.accountRole = role;
        this.passwordHash = hash;
        this.createdAt = createdAt;
    }

    public String fullName() { return fullName; }
    public Role role() { return accountRole.name(); }
    public boolean active() { return status == Status.ACTIVE; }
    public String login() { return login; }
    String passwordHash() { return passwordHash; }
    Status status() { return status; }
    String officeAddress() { return officeAddress; }
    String jobTitle() { return jobTitle; }

    void updateProfile(String login, String fullName, String officeAddress, String jobTitle) {
        this.login = login;
        this.fullName = fullName;
        this.officeAddress = officeAddress;
        this.jobTitle = jobTitle;
    }

    void assign(AccountRole role, Instant now) {
        accountRole = role;
        accessChangedAt = now;
    }

    void block() {
        status = Status.BLOCKED;
    }
}
