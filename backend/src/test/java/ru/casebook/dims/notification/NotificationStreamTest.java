package ru.casebook.dims.notification;

import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.auth.SessionClosed;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.util.List;
import java.util.Set;

import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.actor;
import static ru.casebook.dims.Fixtures.employee;
import static ru.casebook.dims.auth.Role.*;

class NotificationStreamTest {
    private final CaseAccess access = mock();
    private final ApplicationEventPublisher events = mock();
    private final NotificationStream stream = new NotificationStream(access, events);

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
