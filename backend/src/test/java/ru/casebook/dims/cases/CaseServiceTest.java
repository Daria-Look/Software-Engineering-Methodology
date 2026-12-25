package ru.casebook.dims.cases;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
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
    void filtersCasesAndStatusCountersWithinTheSameMembership() {
        var page = PageRequest.of(0, 10);
        var file = persisted(new CaseFile(input, 1, NOW), 9);
        file.register();
        when(cases.search(1, "багаж", "HIGH", 1L, "NEW", page)).thenReturn(new PageImpl<>(List.of(file), page, 1));
        when(users.findAllById(Set.of(1L))).thenReturn(List.of(owner));
        CaseRepository.StatusCount count = mock();
        when(count.getStatus()).thenReturn("NEW");
        when(count.getTotal()).thenReturn(1L);
        when(cases.totals(1, "багаж", "HIGH", 1L)).thenReturn(List.of(count));

        var registry = service.list(actor, " багаж ", Priority.HIGH, 1L, CaseFile.Status.NEW, 0, 10);
        assertThat(registry.totals()).containsEntry("NEW", 1L);
        assertThat(registry.cases().items()).singleElement().satisfies(row -> {
            assertThat(row.responsible().id()).isEqualTo(1);
            assertThat(row.number()).isEqualTo("2026-9");
        });
        assertThatThrownBy(() -> service.list(actor, "", null, null, null, -1, 10))
                .isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.list(actor(2, AGENT), "", null, null, null, 0, 10))
                .isInstanceOf(ApiException.class);
    }

    @Test
    void searchesWithinTheCurrentUsersCasesAndPreservesTheMatchedRelationship() {
        CaseRepository.SearchHit hit = mock();
        when(hit.getCaseId()).thenReturn(9L);
        when(hit.getCaseNumber()).thenReturn("2026-9");
        when(hit.getCaseTitle()).thenReturn("Пропажа");
        when(hit.getKind()).thenReturn("EVIDENCE");
        when(hit.getId()).thenReturn(12L);
        when(hit.getLabel()).thenReturn("Записка");
        when(hit.getExcerpt()).thenReturn("Найдена · Вокзал");
        when(hit.isRelated()).thenReturn(true);
        when(hit.getTotal()).thenReturn(11L);
        when(cases.materials(1, "Вокзал", 10, 10)).thenReturn(List.of(hit));

        var result = service.search(actor, "  Вокзал ", 1, 10);
        assertThat(result.total()).isEqualTo(11);
        assertThat(result.items()).containsExactly(new CaseController.SearchResult(9, "2026-9",
                "Пропажа", "EVIDENCE", 12, "Записка", "Найдена · Вокзал", true));
        assertThatThrownBy(() -> service.search(actor(2, AGENT), "Вокзал", 0, 10)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.search(actor, "Вокзал", 0, 101)).isInstanceOf(ApiException.class);
        verify(cases).materials(1, "Вокзал", 10, 10);
        verifyNoMoreInteractions(cases);
    }

    @Test
    void retainsTheTotalBeyondTheLastPageWithoutReturningAPhantomRecord() {
        CaseRepository.SearchHit count = mock();
        when(count.getTotal()).thenReturn(11L);
        when(cases.materials(1, "Вокзал", 10, 20)).thenReturn(List.of(count));
        var result = service.search(actor, "Вокзал", 2, 10);
        assertThat(result.total()).isEqualTo(11);
        assertThat(result.items()).isEmpty();
        verify(count).getTotal();
        verifyNoMoreInteractions(count);
    }

    @Test
    void filtersTheStaffPickerAndLimitsTheOwnerListToInvestigationRoles() {
        when(cases.owners(1)).thenReturn(List.of(owner));
        var administrator = employee(2, ADMIN);
        when(users.findByStatusOrderByFullName(UserAccount.Status.ACTIVE)).thenReturn(List.of(owner, administrator));
        assertThat(service.owners(actor)).containsExactly(CaseController.Employee.of(owner));
        assertThat(service.staff(actor)).containsExactly(CaseController.Employee.of(owner));
        assertThatThrownBy(() -> service.owners(actor(3, LAB_ANALYST))).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.staff(actor(3, ASSISTANT))).isInstanceOf(ApiException.class);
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
