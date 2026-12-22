package ru.casebook.dims.lab;

import org.junit.jupiter.api.Test;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.AnalystAccessChanged;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.cases.CaseReopened;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.evidence.Evidence;
import ru.casebook.dims.notification.NotificationService;
import ru.casebook.dims.task.TaskItem;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.LAB_ANALYST;
import static ru.casebook.dims.domain.Priority.HIGH;

class LabQueueTest {
    private final LabRequestRepository requests = mock();
    private final CaseRepository cases = mock();
    private final CaseAccess access = mock();
    private final AuditService audit = mock();
    private final NotificationService notices = mock();
    private final LabQueue queue = new LabQueue(requests, cases, access, audit, notices, CLOCK);

    private LabRequest started(long analyst) {
        Evidence evidence = mock();
        when(evidence.caseId()).thenReturn(9L);
        var task = persisted(new TaskItem(9, 1, analyst, "Сплав", "Состав", HIGH, NOW.minusSeconds(1), false, NOW), 7);
        var lab = persisted(new LabRequest(evidence, task, 1, "Сплав", "Состав", NOW), 8);
        lab.register();
        lab.accept(analyst, NOW);
        return lab;
    }

    @Test
    void skipsRetainedAndClosedCases() {
        when(requests.assignedCases(2)).thenReturn(List.of(8L, 9L));
        CaseFile file = mock();
        when(file.closed()).thenReturn(true);
        when(cases.lock(9)).thenReturn(Optional.of(file));

        queue.accessChanged(new AnalystAccessChanged(1, 2, Set.of(8L)));

        verify(cases, only()).lock(9);
        verify(requests, only()).assignedCases(2);
        verifyNoInteractions(access, audit, notices);
    }

    @Test
    void keepsDeadlinesAndNotifiesOnlyEligibleAnalysts() {
        var lab = started(2);
        var active = employee(3, LAB_ANALYST);
        when(requests.pendingAssignments(9)).thenReturn(List.of(lab));
        when(access.active(9, LAB_ANALYST)).thenReturn(List.of(active));

        queue.reopened(new CaseReopened(1, 9));

        assertThat(lab.status()).isEqualTo(LabRequest.Status.CREATED);
        assertThat(lab.task().assigneeId()).isNull();
        assertThat(lab.task().status()).isEqualTo(TaskItem.Status.OVERDUE);
        assertThat(lab.task().deadline()).isEqualTo(NOW.minusSeconds(1));
        verify(notices, only()).send(eq(3L), eq("LAB_REQUEUED"), eq("LAB"), eq(8L), eq(9L), contains("Э-8"));
        verify(audit).record(1L, "TASK_REASSIGN", "LAB", 8L, Map.of("userId", 2L, "caseId", 9L, "taskId", 7L));

        lab.accept(3, NOW);
        lab.finish(3, "Медь", NOW);
        assertThatThrownBy(() -> lab.returnToQueue(NOW)).hasMessageContaining("завершена");
        assertThat(lab.task().assigneeId()).isEqualTo(3L);
    }

    @Test
    void keepsTheAssignmentIfAccessWasRestoredBeforeReopening() {
        var lab = started(2);
        var analyst = employee(2, LAB_ANALYST);
        when(requests.pendingAssignments(9)).thenReturn(List.of(lab));
        when(access.active(9, LAB_ANALYST)).thenReturn(List.of(analyst));

        queue.reopened(new CaseReopened(1, 9));

        assertThat(lab.status()).isEqualTo(LabRequest.Status.IN_PROGRESS);
        assertThat(lab.task().assigneeId()).isEqualTo(2L);
        verifyNoInteractions(notices, audit);
    }
}
