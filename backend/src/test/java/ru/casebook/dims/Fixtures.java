package ru.casebook.dims;

import org.springframework.test.util.ReflectionTestUtils;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.domain.EntityId;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.UUID;

import static org.mockito.Mockito.*;

public final class Fixtures {
    private Fixtures() {}

    public static final Instant NOW = Instant.parse("2026-03-01T10:00:00Z");
    public static final Clock CLOCK = Clock.fixed(NOW, ZoneOffset.UTC);

    public static Actor actor(long id, Role role) {
        return new Actor(id, role, UUID.randomUUID(), 0, NOW.plusSeconds(28_800));
    }

    public static UserAccount employee(long id, Role role) {
        UserAccount user = mock();
        when(user.id()).thenReturn(id);
        when(user.role()).thenReturn(role);
        when(user.fullName()).thenReturn("Сотрудник " + id);
        when(user.active()).thenReturn(true);
        return user;
    }

    public static <T extends EntityId> T persisted(T item, long id) {
        ReflectionTestUtils.setField(item, "id", id);
        return item;
    }
}
