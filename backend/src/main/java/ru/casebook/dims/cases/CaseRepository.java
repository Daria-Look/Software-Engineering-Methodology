package ru.casebook.dims.cases;

import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import ru.casebook.dims.auth.UserAccount;

import java.util.List;
import java.util.Optional;

public interface CaseRepository extends JpaRepository<CaseFile, Long> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from CaseFile c where c.id = :id")
    Optional<CaseFile> lock(long id);

    @Query("""
            select u from UserAccount u where u.id in (
                select c.responsibleUserId from CaseFile c join CaseMember m on m.id.caseId = c.id
                where m.id.userId = :userId)
            order by u.fullName, u.id
            """)
    List<UserAccount> owners(long userId);

    @Query("select c from CaseFile c order by c.openedAt desc, c.id desc")
    List<CaseFile> directory();

    String FILTER = """
             from cases c join case_members m on c.id = m.case_id
             where m.user_id = :userId
               and (cast(:priority as text) is null or c.priority = :priority)
               and (cast(:owner as bigint) is null or c.responsible_user_id = :owner)
               and (:term = '' or c.search_vector @@ plainto_tsquery('russian', :term)
                    or position(lower(:term) in lower(c.title)) > 0 or position(:term in c.number) > 0)
            """;

    @Query(value = "select c.* " + FILTER + """
               and (cast(:status as text) is null or c.status = :status)
             order by c.opened_at desc, c.id desc
            """, countQuery = "select count(*) " + FILTER +
            " and (cast(:status as text) is null or c.status = :status)", nativeQuery = true)
    Page<CaseFile> search(long userId, String term, String priority, Long owner, String status, Pageable page);

    interface SearchHit {
        long getCaseId();
        String getCaseNumber();
        String getCaseTitle();
        String getKind();
        long getId();
        String getLabel();
        String getExcerpt();
        boolean isRelated();
    }

    @Query(value = """
            select case_id as "caseId", case_number as "caseNumber", case_title as "caseTitle",
                   kind, id, label, excerpt, related
            from search_case_materials(:userId, :term)
            order by related, case_id desc, kind, id
            """, countQuery = "select count(*) from search_case_materials(:userId, :term)", nativeQuery = true)
    Page<SearchHit> materials(long userId, String term, Pageable page);

    interface StatusCount {
        String getStatus();
        long getTotal();
    }

    @Query(value = "select c.status, count(*) as total " + FILTER + " group by c.status", nativeQuery = true)
    List<StatusCount> totals(long userId, String term, String priority, Long owner);

    interface Workload {
        long getTasks();
        long getLabs();
        long getAllTasks();
        long getAllLabs();
        long getEvidence();
    }

    @Query(value = """
            select t.*, l.*, (select count(*) from evidence where case_id = :id) as evidence
            from (select count(*) as "allTasks",
                         count(*) filter (where status not in ('ACCEPTED','NOT_COMPLETED','CANCELLED')) as tasks
                  from tasks where case_id = :id and review_required) t
            cross join (select count(*) as "allLabs", count(*) filter (where status <> 'COMPLETED') as labs
                        from lab_requests where case_id = :id) l
            """, nativeQuery = true)
    Workload workload(long id);
}
