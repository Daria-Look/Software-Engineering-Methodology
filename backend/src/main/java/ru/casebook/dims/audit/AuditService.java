package ru.casebook.dims.audit;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.PageResult;

import java.time.Clock;
import java.time.Instant;
import java.util.Map;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AuditService {
    private final AuditRepository logs;
    private final Clock clock;

    AuditService(AuditRepository logs, Clock clock) {
        this.logs = logs;
        this.clock = clock;
    }

    public record Entry(long id, Long actorId, String action, String objectType, Long objectId, Instant occurredAt,
                        Map<String, Object> details) {}

    public void record(Long actorId, String action, String type, Long id, Map<String, Object> details) {
        logs.save(new AuditLog(actorId, action, type, id, clock.instant(), details));
    }

    public void record(Long actorId, String action, String type, Long id) {
        record(actorId, action, type, id, Map.of());
    }

    @Transactional(readOnly = true)
    public PageResult<Entry> search(Long actorId, String type, int page, int size) {
        return PageResult.from(logs.search(actorId, type, PageResult.request(page, size)).map(AuditLog::entry));
    }
}
