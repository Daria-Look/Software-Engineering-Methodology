package ru.casebook.dims.task;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TaskRepository extends JpaRepository<TaskItem, Long> {
    Optional<TaskItem> findByCaseIdAndId(long caseId, long id);

    @Query("""
            select t from TaskItem t join CaseMember m on m.id.caseId = t.caseId
            where m.id.userId = :actorId and t.reviewRequired
            and (:caseId is null or t.caseId = :caseId)
            and (:ownOnly = false or t.assigneeId = :actorId)
            order by t.deadline, t.id
            """)
    List<TaskItem> visible(long actorId, Long caseId, boolean ownOnly);

    @Query("""
            select count(t) > 0 from TaskItem t where t.caseId = :caseId and t.assigneeId = :userId
               and t.reviewRequired and t.status <> 'CANCELLED'
            """)
    boolean assigned(long caseId, long userId);

    @Query("""
            select t from TaskItem t join CaseFile c on c.id = t.caseId
            where t.status in :statuses and t.deadline <= :now and c.status <> 'CLOSED'
            order by t.caseId, t.id
            """)
    List<TaskItem> due(Collection<TaskItem.Status> statuses, Instant now, Pageable page);

    List<TaskItem> findByCaseIdOrderById(long caseId);
}
