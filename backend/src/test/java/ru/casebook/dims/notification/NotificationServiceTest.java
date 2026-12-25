package ru.casebook.dims.notification;

import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.Role;

import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;

class NotificationServiceTest {
    private final NotificationRepository inbox = mock();
    private final ApplicationEventPublisher events = mock();
    private final NotificationService notices = new NotificationService(inbox, events, CLOCK);

    @Test
    void savesTheMessageBeforePublishingToItsRecipient() {
        notices.send(8, "ASSIGNED", "TASK", 2, 4L, "Осмотр");
        var saved = ArgumentCaptor.forClass(Notification.class);
        var order = inOrder(inbox, events);
        order.verify(inbox).save(saved.capture());
        order.verify(events).publishEvent(new NotificationService.Changed(8));
        assertThat(persisted(saved.getValue(), 9).deliver(NOW)).isEqualTo(
                new NotificationService.Item(9, "ASSIGNED", "TASK", 2, 4L, "Осмотр", NOW, null));
    }

    @Test
    void aFailedWriteDoesNotSignalAnInboxChange() {
        when(inbox.save(any())).thenThrow(new IllegalStateException());
        assertThatThrownBy(() -> notices.send(8, "ASSIGNED", "TASK", 2, 4L, "Осмотр"))
                .isInstanceOf(IllegalStateException.class);
        verifyNoInteractions(events);
    }

    @Test
    void deliversOnlyVisibleMessagesAndDoesNotMarkThemRead() {
        var user = actor(8, Role.AGENT);
        var message = persisted(new Notification(8, "ASSIGNED", "TASK", 2, 4L, "Осмотр", NOW), 9);
        var first = PageRequest.of(0, 25);
        when(inbox.visible(8, first)).thenReturn(new PageImpl<>(List.of(message), first, 1));
        when(inbox.unread(8)).thenReturn(1L);
        var result = notices.list(user, 0);
        assertThat(result.unread()).isOne();
        assertThat(result.notifications().items()).singleElement().satisfies(item -> assertThat(item.readAt()).isNull());
        assertThat(message).extracting("deliveredAt").isEqualTo(NOW);
        assertThatThrownBy(() -> notices.list(user, -1)).isInstanceOf(ApiException.class);
        verifyNoInteractions(events);
    }

    @Test
    void marksOneOrAllMessagesForTheSpecifiedOwner() {
        notices.markRead(8, 9L);
        notices.markRead(8, null);
        verify(inbox).markRead(8, 9L, NOW);
        verify(inbox).markRead(8, null, NOW);
        verify(events, times(2)).publishEvent(new NotificationService.Changed(8));
        doThrow(new IllegalStateException()).when(inbox).markRead(8, 10L, NOW);
        assertThatThrownBy(() -> notices.markRead(8, 10L)).isInstanceOf(IllegalStateException.class);
        verifyNoMoreInteractions(events);
    }
}
