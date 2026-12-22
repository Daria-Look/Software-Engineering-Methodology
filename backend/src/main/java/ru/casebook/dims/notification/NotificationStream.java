package ru.casebook.dims.notification;

import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.SessionClosed;

import java.io.IOException;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

@Component
class NotificationStream {
    private final Map<SseEmitter, Actor> clients = new ConcurrentHashMap<>();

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
        try {
            emitter.send(SseEmitter.event().name(event).data(1));
            if (event.equals("logout")) emitter.complete();
        } catch (IOException | IllegalStateException disconnected) {
            clients.remove(emitter);
        }
    }
}
