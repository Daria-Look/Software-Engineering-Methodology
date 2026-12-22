package ru.casebook.dims.graph;

import org.springframework.data.jpa.repository.JpaRepository;

interface GraphRepository extends JpaRepository<RelationshipGraph, Long> {
    RelationshipGraph findByCaseId(long caseId);
}
