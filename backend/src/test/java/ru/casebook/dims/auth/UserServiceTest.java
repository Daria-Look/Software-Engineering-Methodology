package ru.casebook.dims.auth;

import org.junit.jupiter.api.Test;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.notification.NotificationService;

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
    private final UserService service = new UserService(users, roles, mock(), access, auth, audit, notices, CLOCK);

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
