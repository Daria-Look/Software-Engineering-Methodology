package ru.casebook.dims.notification;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.PageResult;
import ru.casebook.dims.auth.Actor;

import java.time.Clock;
import java.time.Instant;

@Service
public class NotificationService {
    private final NotificationRepository inbox;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    NotificationService(NotificationRepository inbox, ApplicationEventPublisher events, Clock clock) {
        this.inbox = inbox;
        this.events = events;
        this.clock = clock;
    }

    record Changed(long userId) {}
    record Item(long id, String type, String objectType, long objectId, Long caseId, String message,
                Instant createdAt, Instant readAt) {}
    record Inbox(PageResult<Item> notifications, long unread, long accountVersion) {}

    @Transactional(propagation = Propagation.MANDATORY)
    public void send(long userId, String type, String objectType, long objectId, Long caseId, String message) {
        inbox.save(new Notification(userId, type, objectType, objectId, caseId, message, clock.instant()));
        events.publishEvent(new Changed(userId));
    }

    @Transactional
    public Inbox list(Actor actor, int page) {
        var now = clock.instant();
        var result = inbox.visible(actor.id(), PageResult.request(page, 25));
        return new Inbox(PageResult.from(result.map(n -> n.deliver(now))), inbox.unread(actor.id()), actor.accountVersion());
    }

    @Transactional
    public void markRead(long userId, Long id) {
        inbox.markRead(userId, id, clock.instant());
        events.publishEvent(new Changed(userId));
    }
}
