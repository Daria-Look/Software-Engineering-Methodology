package ru.casebook.dims.cases;

import jakarta.persistence.*;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;
import java.time.ZoneOffset;

@Entity
@Table(name = "cases")
public class CaseFile extends Versioned {
    public enum Status { NEW, IN_PROGRESS, CLOSED }

    private String number;
    private String title;
    private String description;
    private String category;
    @Enumerated(EnumType.STRING)
    private Priority priority;
    @Enumerated(EnumType.STRING)
    private Status status = Status.NEW;
    private long responsibleUserId;
    private long createdBy;
    private Instant openedAt;
    private Instant closedAt;
    private Long closedBy;
    private Instant createdAt;
    private Instant updatedAt;

    protected CaseFile() {}

    CaseFile(CaseRequest request, long actorId, Instant now) {
        this.createdBy = actorId;
        this.createdAt = now;
        update(request, now);
    }

    @PrePersist
    void register() {
        number = openedAt.atZone(ZoneOffset.UTC).getYear() + "-" + id();
    }

    void update(CaseRequest request, Instant now) {
        checkOpen();
        title = request.title().strip();
        description = request.description().strip();
        openedAt = request.openedAt().atStartOfDay(ZoneOffset.UTC).toInstant();
        category = request.category() == null || request.category().isBlank() ? "Другое" : request.category().strip();
        priority = request.priority();
        responsibleUserId = request.responsibleUserId();
        updatedAt = now;
    }

    void transition(Status next, long actorId, Instant now) {
        if (next == Status.NEW || status == next) {
            throw ApiException.conflict("Недопустимая смена статуса дела");
        }
        status = next;
        closedAt = next == Status.CLOSED ? now : null;
        closedBy = next == Status.CLOSED ? actorId : null;
        updatedAt = now;
    }

    public void checkOpen() {
        if (closed()) throw ApiException.conflict("Дело закрыто. Возобновите расследование, чтобы внести изменения.");
    }

    public String number() { return number; }
    public String title() { return title; }
    public String description() { return description; }
    public String category() { return category; }
    public Priority priority() { return priority; }
    public Status status() { return status; }
    public boolean closed() { return status == Status.CLOSED; }
    public long responsibleUserId() { return responsibleUserId; }
    public long createdBy() { return createdBy; }
    public Instant openedAt() { return openedAt; }
    public Instant closedAt() { return closedAt; }
    public Long closedBy() { return closedBy; }
}
