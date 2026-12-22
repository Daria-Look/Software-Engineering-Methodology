package ru.casebook.dims.materials;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

interface SceneRepository extends JpaRepository<IncidentScene, Long> {
    List<IncidentScene> findByCaseIdOrderById(long caseId);
    Optional<IncidentScene> findByCaseIdAndId(long caseId, long id);
}
