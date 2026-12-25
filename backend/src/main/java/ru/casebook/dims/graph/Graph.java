package ru.casebook.dims.graph;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import ru.casebook.dims.domain.Priority;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

public record Graph(long version, List<Node> nodes, List<Edge> relationships, int total, int page, int limit) {
    public enum Type { CASE, EVIDENCE, PERSON, LOCATION, INTERVIEW, HYPOTHESIS, TASK, LAB }
    public enum FactRole { SUPPORTS, REFUTES }
    public enum State { DRAFT, ACTIVE, CONFIRMED, REJECTED }

    public record Ref(@NotNull Type type, @NotNull @Positive Long id) {}
    public record Node(Ref ref, String label, String detail, long version) {}
    public record Edge(long id, Ref source, Ref target, String relationshipType, BigDecimal confidence,
                       Priority importance, long createdBy, Instant createdAt) {}
    public record Fact(@NotNull @Positive Long relationshipId, @NotNull FactRole role) {}
    public record Theory(long id, String title, String description, BigDecimal confidenceLevel, State status,
                         List<Fact> facts, long createdBy, Instant createdAt, long version) {}
    public record Subject(Ref ref, String label) {}
    public record Analysis(long version, List<Theory> hypotheses, List<Edge> relationships, List<Subject> subjects) {}

    record NewEdge(@Valid @NotNull Ref source, @Valid @NotNull Ref target,
                   @NotBlank @Size(max = 80) String relationshipType,
                   @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal confidence,
                   @NotNull Priority importance, FactRole factRole) {}
    record HypothesisInput(@Positive Long id, Long version,
                           @NotBlank @Size(max = 250) String title,
                           @NotBlank @Size(max = 30000) String description,
                           @NotNull @DecimalMin("0") @DecimalMax("1") @Digits(integer = 1, fraction = 4) BigDecimal confidenceLevel,
                           State status, @NotNull @Size(max = 200) List<@NotNull @Valid Fact> facts) {}
    record Command(@NotNull @PositiveOrZero Long expectedVersion,
                   @NotNull @Size(max = 200) List<@NotNull @Valid NewEdge> relationships,
                   @Valid HypothesisInput hypothesis) {}
}
