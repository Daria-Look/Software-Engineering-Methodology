package ru.casebook.dims.lab;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.AnalystAccessChanged;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseReopened;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.notification.NotificationService;

import java.time.Clock;
import java.util.Map;
import java.util.stream.Collectors;

import static ru.casebook.dims.auth.Role.LAB_ANALYST;

@Component
class LabQueue {
    private final LabRequestRepository requests;
    private final CaseRepository cases;
    private final CaseAccess access;
    private final AuditService audit;
    private final NotificationService notices;
    private final Clock clock;

    LabQueue(LabRequestRepository requests, CaseRepository cases, CaseAccess access,
             AuditService audit, NotificationService notices, Clock clock) {
        this.requests = requests;
        this.cases = cases;
        this.access = access;
        this.audit = audit;
        this.notices = notices;
        this.clock = clock;
    }

    @EventListener
    void accessChanged(AnalystAccessChanged event) {
        for (long caseId : requests.assignedCases(event.analystId())) {
            if (event.retainedCases().contains(caseId)) continue;
            var file = cases.lock(caseId).orElseThrow();
            if (!file.closed()) checkAssignments(caseId, event.adminId());
        }
    }

    @EventListener
    void reopened(CaseReopened event) {
        checkAssignments(event.caseId(), event.actorId());
    }

    private void checkAssignments(long caseId, long actorId) {
        var assigned = requests.pendingAssignments(caseId);
        if (assigned.isEmpty()) return;
        var analysts = access.active(caseId, LAB_ANALYST).stream().map(UserAccount::id).collect(Collectors.toSet());
        for (var lab : assigned) {
            var previous = lab.task().assigneeId();
            if (analysts.contains(previous)) continue;
            lab.returnToQueue(clock.instant());
            audit.record(actorId, "TASK_REASSIGN", "LAB", lab.id(),
                    Map.of("userId", previous, "caseId", caseId, "taskId", lab.task().id()));
            for (long analyst : analysts) {
                notices.send(analyst, "LAB_REQUEUED", "LAB", lab.id(), caseId,
                        "Экспертиза № " + lab.number() + " возвращена в общую очередь. " + lab.analysisType());
            }
        }
    }
}
