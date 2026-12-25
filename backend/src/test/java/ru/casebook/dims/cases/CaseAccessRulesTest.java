package ru.casebook.dims.cases;

import org.junit.jupiter.api.Test;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.UserRepository;

import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;

class CaseAccessRulesTest {
    private final CaseRepository cases = mock();
    private final MemberRepository membership = mock();
    private final UserRepository users = mock();
    private final CaseAccess access = new CaseAccess(cases, membership, users, CLOCK);

    @Test
    void readAndLockRequireMembershipAndNeverGiveAdminsCaseData() {
        var detective = actor(1, DETECTIVE);
        var admin = actor(2, ADMIN);
        CaseFile file = mock();
        when(cases.findById(9L)).thenReturn(Optional.of(file));
        when(cases.lock(9L)).thenReturn(Optional.of(file));
        assertThatThrownBy(() -> access.read(detective, 9)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> access.lock(detective, 9)).isInstanceOf(ApiException.class);
        when(membership.existsById(new CaseMember.Key(9, 1))).thenReturn(true);
        assertThat(access.read(detective, 9)).isSameAs(file);
        assertThat(access.lock(detective, 9)).isSameAs(file);
        assertThat(access.edit(detective, 9)).isSameAs(file);
        doThrow(ApiException.conflict("Дело закрыто")).when(file).checkOpen();
        assertThatThrownBy(() -> access.edit(detective, 9)).hasMessageContaining("закрыто");
        assertThatThrownBy(() -> access.read(admin, 9)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> access.lock(admin, 9)).isInstanceOf(ApiException.class);
    }

    @Test
    void selectsOnlyActiveParticipantsWithTheRequiredRole() {
        var agent = employee(1, AGENT);
        var blocked = employee(2, AGENT);
        var analyst = employee(3, LAB_ANALYST);
        when(blocked.active()).thenReturn(false);
        when(membership.members(9)).thenReturn(List.of(agent, blocked, analyst));
        when(users.findById(1L)).thenReturn(Optional.of(agent));
        when(users.findById(2L)).thenReturn(Optional.of(blocked));
        when(membership.existsById(new CaseMember.Key(9, 1))).thenReturn(true);
        assertThat(access.members(9)).containsExactly(agent, blocked, analyst);
        assertThat(access.active(9, AGENT)).containsExactly(agent);
        assertThat(access.active(10, AGENT)).isEmpty();
        assertThat(access.participant(9, 1, AGENT)).isSameAs(agent);
        assertThatThrownBy(() -> access.participant(9, 1, LAB_ANALYST)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> access.participant(10, 1, AGENT)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> access.participant(9, 2, AGENT)).isInstanceOf(ApiException.class);
        assertThatThrownBy(() -> access.user(4)).isInstanceOf(ApiException.class);
    }

    @Test
    void locksOnlyChangedCasesInIdOrderWhenReplacingGrants() {
        when(membership.grants(3)).thenReturn(Set.of(1L, 3L));
        CaseFile file = mock();
        when(cases.lock(anyLong())).thenReturn(Optional.of(file));
        access.replaceGrants(actor(2, ADMIN), 3, Set.of(1L, 2L));
        var order = inOrder(cases, membership);
        order.verify(cases).lock(2L);
        order.verify(membership).save(any(CaseMember.class));
        order.verify(cases).lock(3L);
        order.verify(membership).deleteById(new CaseMember.Key(3, 3));
        verify(cases, never()).lock(1L);
    }

    @Test
    void invalidCaseOrRoleCannotGrantAccess() {
        assertThatThrownBy(() -> access.replaceGrants(actor(1, DETECTIVE), 3, Set.of(1L)))
                .isInstanceOf(ApiException.class);
        verifyNoInteractions(cases, membership);
        assertThatThrownBy(() -> access.replaceGrants(actor(2, ADMIN), 3, Set.of(8L)))
                .hasMessageContaining("дело не найдено");
        verify(membership, never()).save(any());
        verify(membership, never()).deleteById(any());
    }
}
