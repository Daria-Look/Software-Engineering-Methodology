package ru.casebook.dims.auth;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.notification.NotificationService;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.UserController.*;

class UserServiceTest {
    private final Actor admin = actor(1, Role.ADMIN);
    private final UserRepository users = mock();
    private final RoleRepository roles = mock();
    private final CaseAccess access = mock();
    private final AuthService auth = mock();
    private final AuditService audit = mock();
    private final NotificationService notices = mock();
    private final CaseRepository cases = mock();
    private final ApplicationEventPublisher events = mock();
    private final UserService service = new UserService(users, roles, cases, access, auth, audit, notices, events, CLOCK);

    private AccountRole role(Role value) {
        AccountRole role = mock();
        when(role.name()).thenReturn(value);
        return role;
    }

    private UserAccount employee() {
        var user = persisted(new UserAccount("one", "Иван", role(Role.AGENT), "encoded", NOW), 2);
        when(users.findById(2L)).thenReturn(Optional.of(user));
        when(users.lock(2L)).thenReturn(Optional.of(user));
        return user;
    }

    @Test
    void mapsTheFilteredEmployeePageAndTheCasePickerWithoutExposingCredentials() {
        var user = employee();
        var page = PageRequest.of(1, 10);
        when(users.search("Иван", Role.AGENT, UserAccount.Status.ACTIVE, page))
                .thenReturn(new PageImpl<>(List.of(user), page, 11));
        var result = service.search(" Иван ", Role.AGENT, UserAccount.Status.ACTIVE, 1, 10);
        assertThat(result.total()).isEqualTo(11);
        assertThat(result.items()).containsExactly(Row.of(user));
        assertThatThrownBy(() -> service.search("", null, null, 0, 101)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.details(99)).hasMessageContaining("не найден");

        CaseFile file = mock();
        when(file.id()).thenReturn(8L);
        when(file.title()).thenReturn("Пропажа");
        when(file.number()).thenReturn("2026-8");
        when(cases.directory()).thenReturn(List.of(file));
        assertThat(service.directory()).containsExactly(new Option(8L, "Пропажа", "2026-8"));
    }

    @Test
    void grantsInitialAccessOnlyAfterCreatingTheEmployee() {
        var user = employee();
        var input = new Create(user.fullName(), user.login(), "unused", Role.AGENT, Set.of(8L));
        when(auth.create("one", "Иван", Role.AGENT, "unused", 1L)).thenReturn(user);
        when(access.grants(2)).thenReturn(input.caseIds());
        var result = service.create(admin, input);
        var order = inOrder(auth, access, audit);
        order.verify(auth).create("one", "Иван", Role.AGENT, "unused", 1L);
        order.verify(access).replaceGrants(admin, 2, input.caseIds());
        order.verify(audit).record(eq(1L), eq("ACCESS_CHANGED"), eq("USER"), eq(2L), anyMap());
        assertThat(result.caseIds()).containsExactly(8L);
    }

    @Test
    void refusesToCreateAnAdminWithACaseOrChangeOnesOwnPrivileges() {
        var input = new Create("Иван", "one", "unused", Role.ADMIN, Set.of(8L));
        assertThatThrownBy(() -> service.create(admin, input)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> service.assign(admin, 1, new Access(Role.AGENT, Set.of(), 0L)))
                .hasMessageContaining("собственные полномочия");
        assertThatThrownBy(() -> service.block(actor(7, Role.AGENT), 1, 0)).isInstanceOf(ApiException.class);
        verifyNoInteractions(users, auth, access, audit, notices);
    }

    @Test
    void aRoleChangeRevokesAllSessionsAndNotifiesTheOwner() {
        employee();
        var assistant = role(Role.ASSISTANT);
        when(roles.findByName(Role.ASSISTANT)).thenReturn(assistant);
        var input = new Access(Role.ASSISTANT, Set.of(8L), 0L);
        var details = service.assign(admin, 2, input);
        assertThat(details.user().role()).isEqualTo(Role.ASSISTANT);
        verify(auth).revoke(2);
        verify(access).replaceGrants(admin, 2, input.caseIds());
        verify(notices).send(eq(2L), eq("ACCESS_CHANGED"), eq("USER"), eq(2L), isNull(), anyString());
        verify(users).flush();
    }

    @Test
    void reviewsOutstandingExaminationsWhenAnAnalystLosesAccess() {
        var lab = role(Role.LAB_ANALYST);
        var user = employee();
        user.assign(lab, NOW);
        when(roles.findByName(Role.LAB_ANALYST)).thenReturn(lab);
        when(access.grants(2)).thenReturn(Set.of(8L, 9L));
        service.assign(admin, 2, new Access(Role.LAB_ANALYST, Set.of(9L), 0L));
        verify(events).publishEvent(new AnalystAccessChanged(1, 2, Set.of(9L)));
        service.block(admin, 2, 0);
        verify(events).publishEvent(new AnalystAccessChanged(1, 2, Set.of()));
    }

    @Test
    void unchangedGrantsDoNotWriteOrNotify() {
        employee();
        service.assign(admin, 2, new Access(Role.AGENT, Set.of(), 0L));
        verifyNoInteractions(auth, notices, audit);
        verify(users, never()).flush();
    }

    @Test
    void blockedAndStaleAccountsCannotBeEdited() {
        var user = employee();
        assertThatThrownBy(() -> service.block(admin, 2, 1)).isInstanceOf(ApiException.class);
        assertThat(user.active()).isTrue();
        service.block(admin, 2, 0);
        verify(auth).revoke(2);
        verify(audit).record(1L, "USER_BLOCKED", "USER", 2L);
        assertThat(user.active()).isFalse();
        assertThatThrownBy(() -> service.assign(admin, 2, new Access(Role.AGENT, Set.of(), 0L)))
                .hasMessageContaining("заблокирована");
        verifyNoInteractions(notices);
    }
}
