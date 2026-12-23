package ru.casebook.dims.notification;

import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;
import ru.casebook.dims.auth.Actor;

import java.io.IOException;

@RestController
@RequestMapping("/api/notifications")
class NotificationController {
    private static final Logger log = LoggerFactory.getLogger(NotificationController.class);
    private final NotificationService service;
    private final NotificationStream stream;

    NotificationController(NotificationService service, NotificationStream stream) {
        this.service = service;
        this.stream = stream;
    }

    @GetMapping
    NotificationService.Inbox list(@AuthenticationPrincipal Actor actor, @RequestParam(defaultValue = "0") int page) {
        return service.list(actor, page);
    }

    @PutMapping("/read")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void read(@AuthenticationPrincipal Actor actor, @RequestParam(required = false) Long id) {
        service.markRead(actor.id(), id);
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    SseEmitter subscribe(@AuthenticationPrincipal Actor actor) {
        return stream.subscribe(actor);
    }

    @ExceptionHandler(IOException.class)
    void disconnected(IOException error, HttpServletResponse response) throws IOException {
        String type = response.getContentType();
        if (!response.isCommitted() || type == null || !type.startsWith(MediaType.TEXT_EVENT_STREAM_VALUE)) {
            throw error;
        }
        log.debug("Notification stream disconnected", error);
    }
}
