package ru.casebook.dims.audit;

import java.time.Instant;
import java.util.Map;

record AuditEntry(long id, Long actorId, String actorName, String action, String objectType, Long objectId,
                  Instant occurredAt, Map<String, Object> details) {}
