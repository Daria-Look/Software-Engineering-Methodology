package ru.casebook.dims.graph;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Versioned;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.*;

@Entity
@Table(name = "hypotheses")
class Hypothesis extends Versioned {
    private long caseId;
    private String title;
    private String description;
    @Column(precision = 5, scale = 4)
    private BigDecimal confidenceLevel;
    @Enumerated(EnumType.STRING)
    private Graph.State status = Graph.State.DRAFT;
    private long createdBy;
    private Instant createdAt;

    @ElementCollection
    @CollectionTable(name = "hypothesis_relationships", joinColumns = @JoinColumn(name = "hypothesis_id"))
    @MapKeyColumn(name = "relationship_id")
    @Column(name = "fact_role")
    @Enumerated(EnumType.STRING)
    private Map<Long, Graph.FactRole> facts = new HashMap<>();

    protected Hypothesis() {}

    Hypothesis(long caseId, long actorId, Instant now) {
        this.caseId = caseId;
        this.createdBy = actorId;
        this.createdAt = now;
    }

    void revise(Graph.HypothesisInput input, Map<Long, Graph.FactRole> links) {
        title = input.title().strip();
        description = input.description().strip();
        confidenceLevel = input.confidenceLevel();
        if (id() != null && input.status() != null) status = input.status();
        facts.clear();
        facts.putAll(links);
    }

    Graph.Theory view() {
        var links = facts.entrySet().stream().sorted(Map.Entry.comparingByKey())
                .map(e -> new Graph.Fact(e.getKey(), e.getValue())).toList();
        return new Graph.Theory(id(), title, description, confidenceLevel, status, links, createdBy, createdAt, version());
    }
}
