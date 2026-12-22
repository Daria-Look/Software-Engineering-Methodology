package ru.casebook.dims.cases;

import jakarta.persistence.*;

import java.io.Serializable;
import java.time.Instant;

@Entity
@Table(name = "case_members")
class CaseMember {
    @Embeddable
    record Key(long caseId, long userId) implements Serializable {}

    @EmbeddedId
    private Key id;
    private long addedBy;
    private Instant addedAt;

    protected CaseMember() {}

    CaseMember(long caseId, long userId, long actorId, Instant now) {
        id = new Key(caseId, userId);
        addedBy = actorId;
        addedAt = now;
    }
}
