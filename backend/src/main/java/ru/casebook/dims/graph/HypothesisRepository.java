package ru.casebook.dims.graph;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface HypothesisRepository extends JpaRepository<Hypothesis, Long> {
    @EntityGraph(attributePaths = "facts")
    List<Hypothesis> findByCaseIdOrderById(long caseId);
    Optional<Hypothesis> findByCaseIdAndId(long caseId, long id);
}
