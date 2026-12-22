package ru.casebook.dims.notification;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.SessionClosed;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.time.Clock;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;

class NotificationStreamTest {
    private final CaseAccess access = mock();
    private final ApplicationEventPublisher events = mock();
    private final NotificationStream stream = new NotificationStream(access, events, CLOCK);

    @Test
    void capsTheStreamAtSessionExpiryAndDropsLateGraphEvents() {
        var clock = mock(Clock.class);
        when(clock.instant()).thenReturn(NOW);
        var timed = new NotificationStream(access, events, clock);
        var detective = new Actor(1, DETECTIVE, UUID.randomUUID(), 0, NOW.plusSeconds(8));
        assertThat(timed.subscribe(detective).getTimeout()).isEqualTo(8_000);
        assertThat(timed.subscribe(actor(2, INSPECTOR)).getTimeout()).isEqualTo(900_000);

        when(clock.instant()).thenReturn(detective.expiresAt());
        timed.refreshGraph(new NotificationStream.GraphRefresh(8, Set.of(1L)));
        timed.graphChanged(new MaterialChanged(8));
        verifyNoInteractions(access, events);
    }

    @Test
    void skipsMembershipQueriesWithoutAnActiveDetectiveStream() {
        stream.subscribe(actor(2, INSPECTOR));
        var detective = actor(1, DETECTIVE);
        stream.subscribe(detective);
        stream.close(new SessionClosed(1, detective.sessionId()));
        stream.graphChanged(new MaterialChanged(8));
        verifyNoInteractions(access, events);
    }

    @Test
    void queuesTheCaseIdOnlyForAdmittedDetectives() {
        stream.subscribe(actor(1, DETECTIVE));
        stream.subscribe(actor(2, DETECTIVE));
        stream.subscribe(actor(3, ASSISTANT));
        var admitted = employee(1, DETECTIVE);
        when(access.active(8, DETECTIVE)).thenReturn(List.of(admitted));
        stream.graphChanged(new MaterialChanged(8));
        verify(events, only()).publishEvent(new NotificationStream.GraphRefresh(8, Set.of(1L)));
    }
}
