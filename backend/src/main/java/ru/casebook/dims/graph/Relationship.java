package ru.casebook.dims.graph;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.domain.Versioned;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "relationships")
class Relationship extends Versioned {
    private long graphId;
    @Enumerated(EnumType.STRING)
    private Graph.Type sourceType;
    private long sourceId;
    @Enumerated(EnumType.STRING)
    private Graph.Type targetType;
    private long targetId;
    private String relationshipType;
    @Column(precision = 5, scale = 4)
    private BigDecimal confidence;
    @Enumerated(EnumType.STRING)
    private Priority importance;
    private long createdBy;
    private Instant createdAt;

    protected Relationship() {}

    Relationship(long graphId, Graph.NewEdge edge, long actorId, Instant now) {
        this.graphId = graphId;
        this.sourceType = edge.source().type();
        this.sourceId = edge.source().id();
        this.targetType = edge.target().type();
        this.targetId = edge.target().id();
        this.relationshipType = edge.relationshipType().strip();
        this.confidence = edge.confidence();
        this.importance = edge.importance();
        this.createdBy = actorId;
        this.createdAt = now;
    }

    Graph.Edge view() {
        return new Graph.Edge(id(), new Graph.Ref(sourceType, sourceId), new Graph.Ref(targetType, targetId),
                relationshipType, confidence, importance, createdBy, createdAt);
    }
}
