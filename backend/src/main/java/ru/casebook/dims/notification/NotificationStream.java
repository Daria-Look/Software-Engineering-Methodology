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
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Component
class NotificationStream {
    record GraphRefresh(long caseId, Set<Long> readers) {}

    private final Map<SseEmitter, Actor> clients = new ConcurrentHashMap<>();
    private final CaseAccess access;
    private final ApplicationEventPublisher events;

    NotificationStream(CaseAccess access, ApplicationEventPublisher events) {
        this.access = access;
        this.events = events;
    }

    SseEmitter subscribe(Actor actor) {
        var emitter = new SseEmitter(15 * 60_000L);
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
                if (clients.remove(emitter) != null) send(emitter, "logout");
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
        try {
            emitter.send(SseEmitter.event().name(event).data(value));
            if (event.equals("logout")) emitter.complete();
        } catch (IOException | IllegalStateException disconnected) {
            clients.remove(emitter);
        }
    }
}
