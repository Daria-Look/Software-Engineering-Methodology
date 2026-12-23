package ru.casebook.dims.audit;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

interface AuditRepository extends Repository<AuditLog, Long> {
    AuditLog save(AuditLog entry);

    @Query("""
            select new ru.casebook.dims.audit.AuditEntry(
                entry.id, entry.actorId, actor.fullName, entry.action, entry.objectType,
                entry.objectId, entry.occurredAt, entry.details
            )
            from AuditLog entry left join UserAccount actor on actor.id = entry.actorId
            where (:actorId is null or entry.actorId = :actorId)
              and (:objectType is null or entry.objectType = :objectType)
            order by entry.occurredAt desc, entry.id desc
            """)
    Page<AuditEntry> search(Long actorId, String objectType, Pageable pageable);
}
