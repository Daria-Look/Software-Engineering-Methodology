package ru.casebook.dims.materials;

import jakarta.persistence.*;

import java.io.Serializable;

@Entity
@Table(name = "case_persons")
class CasePerson {
    @Embeddable
    record Key(long caseId, long personId) implements Serializable {}

    @EmbeddedId
    private Key id;
    private String roleInCase;

    protected CasePerson() {}

    CasePerson(long caseId, long personId, String roleInCase) {
        this.id = new Key(caseId, personId);
        this.roleInCase = roleInCase;
    }

    void changeRole(String role) {
        roleInCase = role.strip();
    }
}
