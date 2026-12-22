package ru.casebook.dims.evidence;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface EvidenceRepository extends JpaRepository<Evidence, Long> {
    Optional<Evidence> findByCaseIdAndId(long caseId, long id);
    Optional<Evidence> findByCreatedByAndClientRequestId(long actorId, String requestId);
    List<Evidence> findByCaseIdOrderByFoundAtDescIdDesc(long caseId);

    @Query(value = """
            select e.* from evidence e
            where e.case_id = :caseId and (cast(:author as bigint) is null or e.created_by = :author)
            and (:term = '' or e.search_vector @@ plainto_tsquery('russian', :term)
                 or position(lower(:term) in lower(e.title)) > 0 or position(lower(:term) in lower(e.inventory_number)) > 0)
            order by e.found_at desc, e.id desc
            """, nativeQuery = true)
    List<Evidence> search(long caseId, String term, Long author);

    @Query("""
            select e from Evidence e join CaseMember m on e.caseId = m.id.caseId
            where e.createdBy = :userId and m.id.userId = :userId and exists (
                select t.id from TaskItem t where t.caseId = e.caseId and t.assigneeId = :userId
                and t.status <> 'CANCELLED' and t.reviewRequired)
            order by e.foundAt desc, e.id desc
            """)
    List<Evidence> fieldNotes(long userId);
}
