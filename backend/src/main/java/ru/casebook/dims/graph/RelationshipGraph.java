package ru.casebook.dims.graph;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;

@Entity
@Table(name = "relationship_graphs")
class RelationshipGraph extends Versioned {
    private long caseId;
    private Instant updatedAt;

    protected RelationshipGraph() {}

    RelationshipGraph(long caseId, Instant now) {
        this.caseId = caseId;
        this.updatedAt = now;
    }

    void advance(Instant now) {
        updatedAt = now.isAfter(updatedAt) ? now : updatedAt.plusNanos(1000);
    }
}
