package ru.casebook.dims.task;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.ByteArrayResource;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.cases.MaterialChanged;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.notification.NotificationService;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.domain.Priority.HIGH;
import static ru.casebook.dims.files.AttachmentService.Owner.TASK;
import static ru.casebook.dims.task.TaskController.*;
import static ru.casebook.dims.task.TaskItem.Status.*;

class TaskServiceTest {
    private final TaskRepository tasks = mock();
    private final CaseRepository cases = mock();
    private final UserRepository users = mock();
    private final CaseAccess access = mock();
    private final AttachmentService attachments = mock();
    private final NotificationService notices = mock();
    private final AuditService audit = mock();
    private final ApplicationEventPublisher events = mock();
    private final TaskService service = new TaskService(tasks, cases, users, access, attachments, notices, audit, events, CLOCK);
    private final Actor detective = actor(1, DETECTIVE);
    private final Actor agent = actor(2, AGENT);
    private final CaseFile file = mock();
    private final TaskItem task = persisted(new TaskItem(9, 1, 2L, "Багаж", "Осмотреть вагон",
            HIGH, NOW, true, NOW.minusSeconds(60)), 8);

    @BeforeEach
    void prepare() {
        when(file.id()).thenReturn(9L);
        when(file.openedAt()).thenReturn(NOW.minusSeconds(300));
        when(file.responsibleUserId()).thenReturn(1L);
        when(access.edit(detective, 9)).thenReturn(file);
        when(cases.findAllById(List.of(9L))).thenReturn(List.of(file));
        when(tasks.findByCaseIdAndId(9, 8)).thenReturn(Optional.of(task));
    }

    @Test
    void filtersTheAgentsListAndRejectsAnalysts() {
        when(tasks.visible(2, 9L, true)).thenReturn(List.of(task));
        assertThat(service.list(agent, 9L)).extracting(Item::id).containsExactly(8L);
        verify(access).read(agent, 9);
        assertThatThrownBy(() -> service.list(actor(3, LAB_ANALYST), null)).isInstanceOf(ApiException.class);
        verify(tasks, only()).visible(2, 9L, true);
    }

    @Test
    void assignsToACaseMemberWithAFutureDeadline() {
        when(tasks.save(any())).thenAnswer(call -> persisted(call.getArgument(0, TaskItem.class), 8));
        var input = new Create("Вокзал", "Опросить дежурного", 2L, HIGH, NOW.plusSeconds(60));
        var saved = service.assign(detective, 9, input);
        assertThat(saved.status()).isEqualTo(ASSIGNED);
        assertThat(saved.deadline()).isEqualTo(input.deadline());
        verify(access).participant(9, 2, AGENT, ASSISTANT);
        verify(tasks).save(any());
        verify(notices).send(eq(2L), eq("TASK_ASSIGNED"), eq("TASK"), eq(8L), eq(9L), contains("Вокзал"));
    }

    @Test
    void deadlineMustBeLaterThanTheTimeOfAssignment() {
        var input = new Create("Вокзал", "Опросить дежурного", 2L, HIGH, NOW);
        assertThatThrownBy(() -> service.assign(detective, 9, input)).isInstanceOf(ApiException.class);
        verifyNoInteractions(tasks, notices, audit);
    }

    @Test
    void publishesTheResultOnlyAfterReviewAndAcceptance() {
        when(access.hasAccess(1, 9)).thenReturn(true);
        var detectives = List.of(employee(1, DETECTIVE), employee(3, DETECTIVE));
        when(access.active(9, DETECTIVE)).thenReturn(detectives);
        task.start(2, NOW.minusSeconds(30));
        var submit = new Command(Action.SUBMIT, 0L, null, null, "Чемодан найден", null);
        assertThat(service.execute(agent, 9, 8, submit, List.of()).status()).isEqualTo(COMPLETED);
        verify(notices, only()).send(eq(1L), eq("TASK_COMPLETED"), eq("TASK"), eq(8L), eq(9L), contains("Получен результат"));
        var review = new Command(Action.REVIEW, 0L, null, null, null, null);
        assertThat(service.execute(detective, 9, 8, review, null).status()).isEqualTo(CHECKING);
        verifyNoInteractions(events);
        var accept = new Command(Action.ACCEPT, 0L, null, null, null, null);
        assertThat(service.execute(detective, 9, 8, accept, null).status()).isEqualTo(ACCEPTED);
        verify(events).publishEvent(new MaterialChanged(9));
        verify(attachments).save(TASK, 8, 2, List.of());
    }

    @Test
    void refusesOutdatedOrUnauthorizedCommands() {
        var outdated = new Command(Action.START, 1L, null, null, null, null);
        assertThatThrownBy(() -> service.execute(agent, 9, 8, outdated, null)).isInstanceOf(ApiException.class);
        var cancel = new Command(Action.CANCEL, 0L, null, null, null, null);
        assertThatThrownBy(() -> service.execute(agent, 9, 8, cancel, null)).isInstanceOf(ApiException.class);
        assertThat(task.status()).isEqualTo(ASSIGNED);
        verify(tasks, never()).flush();
        verifyNoInteractions(attachments, events, notices, audit);
    }

    @Test
    void reportsAnExpiredDeadlineOnceAndRespectsRevokedAccess() {
        when(tasks.due(eq(TaskItem.TIMED), eq(NOW), any())).thenReturn(List.of(task));
        when(cases.lock(9L)).thenReturn(Optional.of(file));
        when(access.hasAccess(2, 9)).thenReturn(true);
        service.checkDeadlines();
        service.checkDeadlines();
        assertThat(task.status()).isEqualTo(OVERDUE);
        verify(audit, only()).record(null, "TASK_OVERDUE", "TASK", 8L);
        verify(notices, only()).send(eq(2L), eq("TASK_OVERDUE"), eq("TASK"), eq(8L), eq(9L), contains("Багаж"));
    }

    @Test
    void neverChangesTasksInAClosedCase() {
        when(tasks.due(eq(TaskItem.TIMED), eq(NOW), any())).thenReturn(List.of(task));
        when(cases.lock(9L)).thenReturn(Optional.of(file));
        when(file.closed()).thenReturn(true);
        service.checkDeadlines();
        assertThat(task.status()).isEqualTo(ASSIGNED);
        verifyNoInteractions(audit, notices);
    }

    @Test
    void permitsOnlyTheAssignedAgentToDownload() {
        ResponseEntity<Resource> response = ResponseEntity.ok(new ByteArrayResource(new byte[]{1}));
        when(attachments.download(TASK, 8, 7)).thenReturn(response);
        assertThat(service.download(agent, 9, 8, 7)).isSameAs(response);
        assertThatThrownBy(() -> service.download(actor(3, AGENT), 9, 8, 7)).isInstanceOf(ApiException.class);
        verify(attachments, only()).download(TASK, 8, 7);
    }
}
