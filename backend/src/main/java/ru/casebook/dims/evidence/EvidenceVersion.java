package ru.casebook.dims.evidence;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import ru.casebook.dims.domain.EntityId;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "evidence_versions")
class EvidenceVersion extends EntityId {
    private long evidenceId;
    private long revision;
    private String description;
    private long changedBy;
    private Instant changedAt;

    protected EvidenceVersion() {}

    EvidenceVersion(Evidence evidence, long revision, long actorId, Instant now) {
        evidenceId = evidence.id();
        this.revision = revision;
        description = evidence.description();
        changedBy = actorId;
        changedAt = now;
    }
}
