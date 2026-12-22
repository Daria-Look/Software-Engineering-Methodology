package ru.casebook.dims.notification;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.auth.SessionClosed;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
class NotificationStream {
    record GraphRefresh(long caseId, Set<Long> readers) {}

    private static final long MAX_STREAM_MILLIS = Duration.ofMinutes(15).toMillis();
    private final Map<SseEmitter, Actor> clients = new ConcurrentHashMap<>();
    private final CaseAccess access;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    NotificationStream(CaseAccess access, ApplicationEventPublisher events, Clock clock) {
        this.access = access;
        this.events = events;
        this.clock = clock;
    }

    SseEmitter subscribe(Actor actor) {
        long remaining = Duration.between(clock.instant(), actor.expiresAt()).toMillis();
        var emitter = new SseEmitter(Math.min(MAX_STREAM_MILLIS, Math.max(1L, remaining)));
        clients.put(emitter, actor);
        emitter.onCompletion(() -> clients.remove(emitter));
        emitter.onTimeout(() -> {
            if (clients.remove(emitter) != null) emitter.complete();
        });
        emitter.onError(error -> clients.remove(emitter));
        send(emitter, "refresh");
        return emitter;
    }

    @TransactionalEventListener
    void refresh(NotificationService.Changed event) {
        clients.forEach((emitter, actor) -> {
            if (actor.id() == event.userId()) send(emitter, "refresh");
        });
    }

    @EventListener
    void graphChanged(MaterialChanged event) {
        if (clients.values().stream().noneMatch(actor -> actor.role() == Role.DETECTIVE)) return;
        var readers = access.active(event.caseId(), Role.DETECTIVE).stream()
                .map(UserAccount::id).collect(Collectors.toUnmodifiableSet());
        events.publishEvent(new GraphRefresh(event.caseId(), readers));
    }

    @TransactionalEventListener
    void refreshGraph(GraphRefresh event) {
        clients.forEach((emitter, actor) -> {
            if (actor.role() == Role.DETECTIVE && event.readers().contains(actor.id())) {
                send(emitter, "graph", event.caseId());
            }
        });
    }

    @TransactionalEventListener
    void close(SessionClosed event) {
        clients.forEach((emitter, actor) -> {
            if (actor.id() == event.userId() && (event.sessionId() == null || actor.sessionId().equals(event.sessionId()))) {
                send(emitter, "logout");
            }
        });
    }

    @Scheduled(fixedDelay = 25000)
    void keepAlive() {
        clients.keySet().forEach(emitter -> send(emitter, "heartbeat"));
    }

    @EventListener(ContextClosedEvent.class)
    void disconnect() {
        clients.keySet().forEach(emitter -> {
            if (clients.remove(emitter) != null) emitter.complete();
        });
    }

    private void send(SseEmitter emitter, String event) {
        send(emitter, event, 1);
    }

    private void send(SseEmitter emitter, String event, long value) {
        var actor = clients.get(emitter);
        if (actor == null) return;
        boolean end = event.equals("logout") || !actor.expiresAt().isAfter(clock.instant());
        if (end && !clients.remove(emitter, actor)) return;
        try {
            emitter.send(end ? SseEmitter.event().name("logout").data(1) : SseEmitter.event().name(event).data(value));
            if (end) emitter.complete();
        } catch (IOException | IllegalStateException disconnected) {
            clients.remove(emitter);
        }
    }
}
