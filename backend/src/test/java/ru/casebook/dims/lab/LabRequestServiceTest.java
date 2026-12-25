package ru.casebook.dims.lab;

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
import ru.casebook.dims.evidence.Evidence;
import ru.casebook.dims.evidence.EvidenceRepository;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.notification.NotificationService;
import ru.casebook.dims.task.TaskItem;
import ru.casebook.dims.task.TaskRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.domain.Priority.HIGH;
import static ru.casebook.dims.files.AttachmentService.Owner.*;
import static ru.casebook.dims.lab.LabRequest.Status.*;
import static ru.casebook.dims.lab.LabRequestController.*;

class LabRequestServiceTest {
    private final LabRequestRepository requests = mock();
    private final LabResultRepository results = mock();
    private final EvidenceRepository evidence = mock();
    private final TaskRepository tasks = mock();
    private final CaseRepository cases = mock();
    private final UserRepository users = mock();
    private final CaseAccess access = mock();
    private final AttachmentService attachments = mock();
    private final AuditService audit = mock();
    private final NotificationService notices = mock();
    private final ApplicationEventPublisher events = mock();
    private final LabRequestService service = new LabRequestService(requests, results, evidence, tasks, cases, users,
            access, attachments, audit, notices, events, CLOCK);
    private final Actor detective = actor(1, DETECTIVE);
    private final Actor analyst = actor(2, LAB_ANALYST);
    private final Evidence item = mock();
    private final Create input = new Create(4L, "Спектральный анализ", "Состав порошка", NOW.plusSeconds(60), null);
    private final Conclusion conclusion = new Conclusion(0L, " Мел ", "Карбонат кальция");
    private LabRequest lab;

    @BeforeEach
    void prepare() {
        CaseFile file = mock();
        when(file.id()).thenReturn(9L);
        when(file.openedAt()).thenReturn(NOW.minusSeconds(60));
        when(access.edit(detective, 9)).thenReturn(file);
        when(cases.findAllById(List.of(9L))).thenReturn(List.of(file));
        when(item.caseId()).thenReturn(9L);
        when(item.id()).thenReturn(4L);
        when(item.importance()).thenReturn(HIGH);
        when(evidence.findByCaseIdAndId(9, 4L)).thenReturn(Optional.of(item));
        var task = persisted(new TaskItem(9, 1, null, input.analysisType(), input.questions(), HIGH,
                input.deadline(), false, NOW), 7);
        lab = persisted(new LabRequest(item, task, 1, input.analysisType(), input.questions(), NOW), 8);
        lab.register();
        when(requests.findByCaseIdAndId(9, 8)).thenReturn(Optional.of(lab));
        doReturn(Optional.of(employee(2, LAB_ANALYST))).when(users).lock(2L);
        doReturn(Optional.of(employee(3, LAB_ANALYST))).when(users).lock(3L);
    }

    @Test
    void analystGetsTheirQueueButAgentCannotListRequests() {
        when(requests.visible(2, 9L, true)).thenReturn(List.of(lab));
        assertThat(service.list(analyst, 9L)).extracting(Item::number).containsExactly("Э-8");
        verify(access).read(analyst, 9);
        assertThatThrownBy(() -> service.list(actor(3, AGENT), 9L)).isInstanceOf(ApiException.class);
        verify(requests, only()).visible(2, 9L, true);
    }

    @Test
    void createsTheTaskAndNotifiesAnalysts() {
        var employee = employee(2, LAB_ANALYST);
        when(access.active(9, LAB_ANALYST)).thenReturn(List.of(employee));
        when(tasks.save(any())).thenAnswer(call -> persisted(call.getArgument(0, TaskItem.class), 7));
        when(requests.save(any())).thenAnswer(call -> {
            var stored = persisted(call.getArgument(0, LabRequest.class), 8);
            stored.register();
            return stored;
        });
        var saved = service.create(detective, 9, input);
        assertThat(saved.taskId()).isEqualTo(7L);
        assertThat(saved.status()).isEqualTo(CREATED);
        verify(item).startExamination(NOW);
        verify(notices).send(eq(2L), eq("LAB_CREATED"), eq("LAB"), eq(8L), eq(9L), contains("Э-8"));
        verify(events).publishEvent(new MaterialChanged(9));
    }

    @Test
    void rejectsADuplicateRequestOrAnEmptyQueueWithoutCreatingATask() {
        when(requests.findByEvidenceIdAndStatusNot(4L, COMPLETED)).thenReturn(Optional.of(lab)).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.create(detective, 9, input)).isInstanceOf(ApiException.class)
                .hasMessageContaining("уже направлена");
        assertThatThrownBy(() -> service.create(detective, 9, input)).isInstanceOf(ApiException.class)
                .hasMessageContaining("лаборант");
        verify(requests, never()).save(any());
        verifyNoInteractions(tasks, events, audit, notices);
    }

    @Test
    void refusesAssignmentsToStaffWhoLostTheirRole() {
        var agent = employee(4, AGENT);
        when(users.lock(4L)).thenReturn(Optional.of(agent));
        var assigned = new Create(4L, input.analysisType(), input.questions(), input.deadline(), 4L);
        assertThatThrownBy(() -> service.create(detective, 9, assigned)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.accept(actor(4, LAB_ANALYST), 9, 8, 0)).isInstanceOf(ApiException.class);
        verifyNoInteractions(tasks, results, notices, audit);
    }

    @Test
    void onlyOneAnalystCanTakeTheRequest() {
        var saved = service.accept(analyst, 9, 8, 0);
        assertThat(saved.analystId()).isEqualTo(2L);
        assertThat(saved.status()).isEqualTo(IN_PROGRESS);
        assertThatThrownBy(() -> service.accept(actor(3, LAB_ANALYST), 9, 8, 0)).isInstanceOf(ApiException.class);
        verify(requests).flush();
        verify(audit, only()).record(2L, "LAB_ACCEPTED", "LAB", 8L);
    }

    @Test
    void storesTheConclusionAndNotifiesTheInitiator() {
        lab.accept(2, NOW);
        when(access.hasAccess(1, 9)).thenReturn(true);
        var stored = persisted(new LabResult(8, 2, "Мел", "Карбонат кальция", NOW), 5);
        when(results.save(any())).thenAnswer(call -> persisted(call.getArgument(0, LabResult.class), 5));
        when(results.findByLabRequestIdIn(List.of(8L))).thenReturn(List.of(stored));
        var saved = service.finish(analyst, 9, 8, conclusion, List.of());
        assertThat(saved.status()).isEqualTo(COMPLETED);
        assertThat(saved.result().conclusion()).isEqualTo("Мел");
        verify(results).save(argThat(r -> r.labRequestId() == 8 && r.conclusion().equals("Мел")));
        verify(item).examined(NOW);
        verify(attachments).save(LAB_RESULT, 5, 2, List.of());
        verify(notices).send(eq(1L), eq("LAB_COMPLETED"), eq("LAB"), eq(8L), eq(9L), contains("Э-8"));
        verify(events).publishEvent(new MaterialChanged(9));
    }

    @Test
    void detectiveRecordsAnAssessmentWithoutChangingTheLabResult() {
        lab.accept(2, NOW);
        lab.finish(2, "Мел", NOW);
        var stored = persisted(new LabResult(8, 2, "Мел", "", NOW), 5);
        when(results.findByLabRequestIdIn(List.of(8L))).thenReturn(List.of(stored));
        var authors = List.of(employee(1, DETECTIVE), employee(2, LAB_ANALYST));
        when(users.findAllById(List.of(2L, 1L))).thenReturn(authors);

        var updated = service.assess(detective, 9, 8, new AssessmentInput(0L, " След из мастерской "));
        assertThat(updated.assessment()).isEqualTo(new Assessment("След из мастерской", 1, "Сотрудник 1", NOW));
        assertThat(updated.result().conclusion()).isEqualTo("Мел");
        verify(access).edit(detective, 9);
        verify(requests).flush();
        verify(audit).record(eq(1L), eq("LAB_ASSESSED"), eq("LAB"), eq(8L), anyMap());
        verify(events).publishEvent(new MaterialChanged(9));
        verify(results, never()).save(any());
    }

    @Test
    void refusesAssessmentsBeforeCompletionOrForTheWrongRoleOrVersion() {
        var input = new AssessmentInput(0L, "След из мастерской");
        assertThatThrownBy(() -> service.assess(analyst, 9, 8, input)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.assess(detective, 9, 8, input)).hasMessageContaining("Дождитесь");
        lab.accept(2, NOW);
        lab.finish(2, "Мел", NOW);
        assertThatThrownBy(() -> service.assess(detective, 9, 8, new AssessmentInput(1L, input.text())))
                .isInstanceOf(ApiException.class);
        verify(requests, never()).flush();
        verifyNoInteractions(results, attachments, audit);
        assertThat(lab.assessment()).isNull();
    }

    @Test
    void rejectsAnUnclaimedOrForeignConclusionBeforeSaving() {
        assertThatThrownBy(() -> service.finish(analyst, 9, 8, conclusion, null)).isInstanceOf(ApiException.class);
        lab.accept(3, NOW);
        assertThatThrownBy(() -> service.finish(analyst, 9, 8, conclusion, null)).isInstanceOf(ApiException.class);
        verifyNoInteractions(results, attachments, events, notices);
        verify(item, never()).examined(any());
    }

    @Test
    void distinguishesOriginalsFromFilesOfTheConclusion() {
        ResponseEntity<Resource> original = ResponseEntity.ok(new ByteArrayResource(new byte[]{1}));
        ResponseEntity<Resource> report = ResponseEntity.ok(new ByteArrayResource(new byte[]{2}));
        var result = persisted(new LabResult(8, 2, "Мел", "", NOW), 5);
        when(attachments.download(EVIDENCE, 4, 6)).thenReturn(original);
        when(attachments.download(LAB_RESULT, 5, 3)).thenReturn(report);
        assertThat(service.download(analyst, 9, 8, 6, true)).isSameAs(original);
        assertThatThrownBy(() -> service.download(analyst, 9, 8, 3, false)).isInstanceOf(ApiException.class);
        when(results.findByLabRequestId(8L)).thenReturn(Optional.of(result));
        assertThat(service.download(analyst, 9, 8, 3, false)).isSameAs(report);
        verify(attachments).download(EVIDENCE, 4, 6);
        verify(attachments).download(LAB_RESULT, 5, 3);
        verifyNoMoreInteractions(attachments);
    }
}
