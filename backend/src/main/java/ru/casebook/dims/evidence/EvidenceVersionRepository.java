package ru.casebook.dims.evidence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.List;

interface EvidenceVersionRepository extends JpaRepository<EvidenceVersion, Long> {
    record Revision(long revision, String description, long changedBy, Instant changedAt) {}

    List<Revision> findByEvidenceIdOrderByRevisionDesc(long evidenceId);

    @Query("select max(v.revision) from EvidenceVersion v where v.evidenceId = :id")
    long lastRevision(long id);
}
