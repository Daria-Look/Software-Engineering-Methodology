package ru.casebook.dims.task;

import jakarta.persistence.*;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.domain.Coordinates;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;
import java.util.EnumSet;

import static ru.casebook.dims.task.TaskItem.Status.*;

@Entity
@Table(name = "tasks")
public class TaskItem extends Versioned {
    public enum Status {
        ASSIGNED, IN_PROGRESS, COMPLETED, CHECKING, REWORK, ACCEPTED, OVERDUE, NOT_COMPLETED, CANCELLED
    }

    static final EnumSet<Status> TIMED = EnumSet.of(ASSIGNED, IN_PROGRESS, REWORK);

    private long caseId;
    private String number;
    private Long assigneeId;
    @Enumerated(EnumType.STRING)
    private Role assigneeRole;
    private long createdBy;
    private String title;
    private String description;
    @Enumerated(EnumType.STRING)
    private Priority priority;
    private Instant deadline;
    @Enumerated(EnumType.STRING)
    private Status status = ASSIGNED;
    private boolean reviewRequired;
    private String resultText;
    private Instant submittedAt;
    private String failureReason;
    private String reviewComment;
    private Long reviewedBy;
    @Embedded
    private Coordinates coordinates;
    private Instant createdAt;
    private Instant updatedAt;

    protected TaskItem() {}

    public TaskItem(long caseId, long creator, Long assigneeId, String title, String description, Priority priority,
                    Instant deadline, boolean reviewRequired, Instant now) {
        this.caseId = caseId;
        this.createdBy = creator;
        this.assigneeId = assigneeId;
        this.assigneeRole = assigneeId == null ? Role.LAB_ANALYST : null;
        this.title = title.strip();
        this.description = description.strip();
        this.priority = priority;
        this.deadline = deadline;
        this.reviewRequired = reviewRequired;
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PrePersist
    void register() {
        number = "П-" + id();
    }

    public void start(long actor, Instant now) {
        require(ASSIGNED, REWORK, OVERDUE);
        if (assigneeId != null && assigneeId != actor) throw ApiException.forbidden();
        assigneeId = actor;
        assigneeRole = null;
        move(deadline.isAfter(now) ? IN_PROGRESS : OVERDUE, now);
    }

    public void submit(String text, Coordinates coordinates, Instant now) {
        require(IN_PROGRESS, OVERDUE);
        if (text == null || text.isBlank()) throw ApiException.invalid("Опишите результат поручения");
        this.resultText = text.strip();
        this.coordinates = coordinates;
        submittedAt = now;
        move(COMPLETED, now);
    }

    void fail(String reason, Coordinates coordinates, Instant now) {
        unfinished();
        if (reason == null || reason.isBlank()) throw ApiException.invalid("Укажите причину невыполнения");
        failureReason = reason.strip();
        this.coordinates = coordinates;
        submittedAt = now;
        move(NOT_COMPLETED, now);
    }

    void review(long reviewer, Instant now) {
        require(COMPLETED);
        reviewedBy = reviewer;
        move(CHECKING, now);
    }

    void decide(boolean accepted, String comment, long reviewer, Instant now) {
        require(CHECKING);
        if (!accepted && (comment == null || comment.isBlank())) throw ApiException.invalid("Укажите, что нужно доработать");
        reviewedBy = reviewer;
        reviewComment = comment;
        move(accepted ? ACCEPTED : REWORK, now);
    }

    void cancel(Instant now) {
        unfinished();
        move(CANCELLED, now);
    }

    void reassign(long assignee, Instant now) {
        unfinished();
        if (assigneeId != null && assigneeId == assignee) throw ApiException.invalid("Выберите другого исполнителя");
        assigneeId = assignee;
        move(deadline.isAfter(now) ? ASSIGNED : OVERDUE, now);
    }

    public void returnToLab(Instant now) {
        unfinished();
        if (reviewRequired) throw ApiException.conflict("Это поручение не связано с экспертизой");
        assigneeId = null;
        assigneeRole = Role.LAB_ANALYST;
        move(status == OVERDUE ? OVERDUE : ASSIGNED, now);
    }

    void extend(Instant value, Instant now) {
        unfinished();
        if (!value.isAfter(deadline) || !value.isAfter(now)) throw ApiException.invalid("Новый срок должен быть позже текущего");
        deadline = value;
        move(status == OVERDUE ? IN_PROGRESS : status, now);
    }

    boolean checkDeadline(Instant now) {
        if (deadline.isAfter(now) || !TIMED.contains(status)) return false;
        move(OVERDUE, now);
        return true;
    }

    private void unfinished() {
        require(ASSIGNED, IN_PROGRESS, OVERDUE, REWORK);
    }

    private void require(Status... possible) {
        for (var allowed : possible) if (status == allowed) return;
        throw ApiException.conflict("Для текущего статуса поручения это действие недоступно");
    }

    private void move(Status next, Instant now) {
        status = next;
        updatedAt = now;
    }

    public long caseId() { return caseId; }
    public String number() { return number; }
    public Long assigneeId() { return assigneeId; }
    public long createdBy() { return createdBy; }
    public String title() { return title; }
    public String description() { return description; }
    public Priority priority() { return priority; }
    public Instant deadline() { return deadline; }
    public Status status() { return status; }
    public boolean reviewRequired() { return reviewRequired; }
    public String resultText() { return resultText; }
    public Instant submittedAt() { return submittedAt; }
    public String failureReason() { return failureReason; }
    public String reviewComment() { return reviewComment; }
    public Long reviewedBy() { return reviewedBy; }
    public Coordinates coordinates() { return coordinates; }
}
