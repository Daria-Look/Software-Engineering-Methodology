package ru.casebook.dims.evidence;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.task.TaskRepository;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.files.AttachmentService.Owner.EVIDENCE;

class EvidenceServiceTest {
    private final EvidenceRepository evidence = mock();
    private final EvidenceVersionRepository versions = mock();
    private final AttachmentService attachments = mock();
    private final TaskRepository tasks = mock();
    private final CaseAccess access = mock();
    private final AuditService audit = mock();
    private final ApplicationEventPublisher events = mock();
    private final EvidenceService service = new EvidenceService(evidence, versions, attachments, tasks, access, audit, events, CLOCK);
    private final Actor assistant = actor(4, ASSISTANT);

    private EvidenceRequest input(String description) {
        return new EvidenceRequest("Ключ", Evidence.Type.MATERIAL, description,
                Priority.HIGH, NOW, "Лестница", null, "client-1", 0L);
    }

    @Test
    void firstSaveCreatesAnInventoryNumberAndRevision() {
        when(evidence.save(any())).thenAnswer(call -> {
            var item = persisted(call.getArgument(0, Evidence.class), 8);
            item.register();
            return item;
        });
        var item = service.create(assistant, 1, input("Медный ключ"), List.of());
        assertThat(item.inventoryNumber()).isEqualTo("У-8");
        assertThat(item.createdBy()).isEqualTo(4);
        verify(evidence).save(any());
        verify(attachments).save(EVIDENCE, 8, 4, List.of());
        verify(events).publishEvent(new MaterialChanged(1));
        assertRevision(1, "Медный ключ");
    }

    @Test
    void aMissingCaseAndAnAgentWithoutWorkCannotCreateEvidence() {
        when(access.edit(assistant, 1)).thenThrow(ApiException.missing("Нет дела"));
        assertThatThrownBy(() -> service.create(assistant, 1, input("Описание"), List.of())).hasMessage("Нет дела");
        assertThatThrownBy(() -> service.create(actor(2, AGENT), 1, input("Описание"), List.of()))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(evidence, versions, attachments, audit, events);
    }

    @Test
    void replayReturnsTheSameRecordOnlyWithinTheOriginalCase() {
        var request = input("Описание");
        var item = persisted(new Evidence(1, 4, request, NOW), 8);
        when(evidence.findByCreatedByAndClientRequestId(4, "client-1")).thenReturn(Optional.of(item));
        assertThat(service.create(assistant, 1, request, List.of()).id()).isEqualTo(8);
        assertThatThrownBy(() -> service.create(assistant, 2, request, List.of())).hasMessageContaining("уже использован");
        verify(evidence, never()).save(any());
        verifyNoInteractions(versions, events, audit);
    }

    @Test
    void savesARevisionOnlyWhenTheDescriptionChanges() {
        var item = persisted(new Evidence(1, 4, input("Описание"), NOW), 8);
        when(evidence.findByCaseIdAndId(1, 8)).thenReturn(Optional.of(item));
        when(versions.lastRevision(8)).thenReturn(3L);
        service.update(assistant, 1, 8, input("Описание"), List.of());
        verifyNoInteractions(versions);
        var updated = service.update(assistant, 1, 8, input("Латунный ключ"), List.of());
        assertThat(updated.description()).isEqualTo("Латунный ключ");
        assertRevision(4, "Латунный ключ");
    }

    @Test
    void aPendingExaminationProtectsTheDescriptionAndFiles() {
        var item = persisted(new Evidence(1, 4, input("Описание"), NOW), 8);
        item.startExamination(NOW);
        when(evidence.findByCaseIdAndId(1, 8)).thenReturn(Optional.of(item));
        assertThatThrownBy(() -> service.update(assistant, 1, 8, input("Правка"), List.of()))
                .hasMessageContaining("экспертизе");
        assertThat(item.description()).isEqualTo("Описание");
        verifyNoInteractions(versions, attachments, events, audit);
    }

    private void assertRevision(long revision, String description) {
        var saved = ArgumentCaptor.forClass(EvidenceVersion.class);
        verify(versions).save(saved.capture());
        assertThat(saved.getValue()).extracting("evidenceId", "revision", "description", "changedBy", "changedAt")
                .containsExactly(8L, revision, description, 4L, NOW);
    }
}
