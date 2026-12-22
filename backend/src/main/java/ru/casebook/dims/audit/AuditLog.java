package ru.casebook.dims.audit;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;
import ru.casebook.dims.domain.EntityId;

import java.time.Instant;
import java.util.Map;

@Entity
@Immutable
@Table(name = "audit_logs")
class AuditLog extends EntityId {
    private Long actorId;
    private String action;
    private String objectType;
    private Long objectId;
    private Instant occurredAt;
    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> details;

    protected AuditLog() {}

    AuditLog(Long actorId, String action, String objectType, Long objectId, Instant at, Map<String, Object> details) {
        this.actorId = actorId;
        this.action = action;
        this.objectType = objectType;
        this.objectId = objectId;
        this.occurredAt = at;
        this.details = details;
    }

    AuditService.Entry entry() {
        return new AuditService.Entry(id(), actorId, action, objectType, objectId, occurredAt, details);
    }
}
