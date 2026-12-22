package ru.casebook.dims.graph;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

interface RelationshipRepository extends JpaRepository<Relationship, Long> {
    List<Relationship> findByGraphIdOrderById(long graphId);
}
