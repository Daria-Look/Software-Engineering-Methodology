package ru.casebook.dims.cases;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.notification.NotificationService;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;

class CaseServiceTest {
    private final CaseRepository cases = mock();
    private final UserRepository users = mock();
    private final CaseAccess access = mock();
    private final AuditService audit = mock();
    private final NotificationService notices = mock();
    private final ApplicationEventPublisher events = mock();
    private final CaseService service = new CaseService(cases, users, access, audit, notices, events, CLOCK);
    private final Actor actor = actor(1, DETECTIVE);
    private final UserAccount owner = employee(1, DETECTIVE);
    private final CaseRepository.Workload pending = mock();
    private final CaseRequest input = new CaseRequest("Пропажа", LocalDate.of(2026, 2, 1),
            Priority.HIGH, "Исчез багаж", "", 1L, Set.of(2L), null);

    @BeforeEach
    void prepare() {
        when(access.user(1)).thenReturn(owner);
        when(cases.workload(9)).thenReturn(pending);
    }

    @Test
    void opensACaseAndNotifiesOnlyTheOtherParticipant() {
        var agent = employee(2, AGENT);
        when(users.findAllById(Set.of(1L, 2L))).thenReturn(List.of(owner, agent));
        when(access.members(9)).thenReturn(List.of(owner, agent));
        when(cases.save(any())).thenAnswer(call -> {
            var file = persisted(call.getArgument(0, CaseFile.class), 9);
            file.register();
            return file;
        });
        var result = service.create(actor, input);
        assertThat(result.summary().number()).isEqualTo("2026-9");
        assertThat(result.summary().status()).isEqualTo(CaseFile.Status.NEW);
        assertThat(result.members()).hasSize(2);
        verify(access).grant(9, 1, 1);
        verify(access).grant(9, 2, 1);
        verify(notices).send(eq(2L), eq("CASE_ACCESS"), eq("CASE"), eq(9L), eq(9L), contains("2026-9"));
        verifyNoMoreInteractions(notices);
        verify(events).publishEvent(new CaseOpened(9));
    }

    @Test
    void rejectsABlockedOwnerBeforeInsertingAnything() {
        when(owner.active()).thenReturn(false);
        assertThatThrownBy(() -> service.create(actor, input)).isInstanceOf(ApiException.class);
        verify(cases, never()).save(any());
        verifyNoInteractions(audit, events, notices);
    }

    @Test
    void requiresAnExistingGrantWhenChangingTheOwner() {
        var file = persisted(new CaseFile(input, 1, NOW), 9);
        var successor = employee(3, INSPECTOR);
        when(access.edit(actor, 9)).thenReturn(file);
        when(access.user(3)).thenReturn(successor);
        var change = new CaseRequest("Новое название", input.openedAt(), Priority.MEDIUM, "Описание", null,
                3L, Set.of(), 0L);
        assertThatThrownBy(() -> service.update(actor, 9, change)).hasMessageContaining("допуск");
        assertThat(file.title()).isEqualTo(input.title());
        verifyNoInteractions(events, audit);
        when(access.hasAccess(3, 9)).thenReturn(true);
        var updated = service.update(actor, 9, change);
        assertThat(updated.summary().responsible().id()).isEqualTo(3);
        assertThat(updated.summary().title()).isEqualTo(change.title());
        verify(cases).flush();
        verify(events).publishEvent(new MaterialChanged(9));
    }

    @Test
    void closingWithPendingWorkRequiresExplicitConfirmation() {
        var file = persisted(new CaseFile(input, 1, NOW), 9);
        when(access.lock(actor, 9)).thenReturn(file);
        when(pending.getTasks()).thenReturn(1L);
        var closed = CaseFile.Status.CLOSED;
        assertThatThrownBy(() -> service.transition(actor, 9, new CaseController.StatusChange(closed, 0L, false)))
                .hasMessageContaining("незавершённые");
        assertThat(file.closed()).isFalse();
        verifyNoInteractions(events, audit);
        var result = service.transition(actor, 9, new CaseController.StatusChange(closed, 0L, true));
        assertThat(result.closedBy()).isEqualTo(actor.id());
        assertThat(result.closedAt()).isEqualTo(NOW);
        verify(cases).flush();
    }

    @Test
    void returnsOnlyAFieldBriefToAnAgent() {
        var agent = actor(2, AGENT);
        when(access.read(agent, 9)).thenReturn(persisted(new CaseFile(input, 1, NOW), 9));
        assertThat(service.get(agent, 9)).isInstanceOf(CaseController.FieldBrief.class);
        verify(access, never()).members(anyLong());
        verify(cases, never()).workload(anyLong());
    }
}
