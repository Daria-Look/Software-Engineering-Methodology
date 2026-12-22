package ru.casebook.dims.lab;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface LabRequestRepository extends JpaRepository<LabRequest, Long> {
    @EntityGraph(attributePaths = {"evidence", "task"})
    Optional<LabRequest> findByCaseIdAndId(long caseId, long id);

    @EntityGraph(attributePaths = {"evidence", "task"})
    List<LabRequest> findByCaseIdOrderById(long caseId);

    Optional<LabRequest> findByEvidenceIdAndStatusNot(long evidenceId, LabRequest.Status status);

    @EntityGraph(attributePaths = {"evidence", "task"})
    @Query("""
            select l from LabRequest l join CaseMember m on m.id.caseId = l.caseId
            where m.id.userId = :actorId and (:caseId is null or l.caseId = :caseId)
            and (:analyst = false or l.task.assigneeId is null or l.task.assigneeId = :actorId)
            order by l.task.deadline, l.id
            """)
    List<LabRequest> visible(long actorId, Long caseId, boolean analyst);
}
