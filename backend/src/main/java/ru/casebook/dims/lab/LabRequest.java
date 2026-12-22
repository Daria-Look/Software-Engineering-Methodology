package ru.casebook.dims.lab;

import jakarta.persistence.*;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.domain.Versioned;
import ru.casebook.dims.evidence.Evidence;
import ru.casebook.dims.task.TaskItem;

import java.time.Instant;

@Entity
@Table(name = "lab_requests")
public class LabRequest extends Versioned {
    public enum Status { CREATED, IN_PROGRESS, COMPLETED }

    private long caseId;
    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    private Evidence evidence;
    @OneToOne(optional = false, fetch = FetchType.LAZY)
    private TaskItem task;
    private long initiatedBy;
    private String number;
    private String analysisType;
    private String questions;
    @Enumerated(EnumType.STRING)
    private Status status = Status.CREATED;
    private Instant createdAt;
    private String assessment;
    private Long assessedBy;
    private Instant assessedAt;

    protected LabRequest() {}

    LabRequest(Evidence evidence, TaskItem task, long initiatedBy, String analysisType, String questions, Instant now) {
        this.caseId = evidence.caseId();
        this.evidence = evidence;
        this.task = task;
        this.initiatedBy = initiatedBy;
        this.analysisType = analysisType.strip();
        this.questions = questions.strip();
        this.createdAt = now;
    }

    @PrePersist
    void register() {
        number = "Э-" + id();
    }

    void accept(long analyst, Instant now) {
        if (status != Status.CREATED) throw ApiException.conflict("Запрос уже принят в работу");
        task.start(analyst, now);
        status = Status.IN_PROGRESS;
    }

    void returnToQueue(Instant now) {
        if (status == Status.COMPLETED) throw ApiException.conflict("Экспертиза уже завершена");
        task.returnToLab(now);
        status = Status.CREATED;
    }

    void finish(long analyst, String conclusion, Instant now) {
        if (status != Status.IN_PROGRESS) throw ApiException.conflict("Сначала примите запрос в работу");
        if (task.assigneeId() == null || task.assigneeId() != analyst) throw ApiException.forbidden();
        task.submit(conclusion, null, now);
        evidence.examined(now);
        status = Status.COMPLETED;
    }

    void assess(long detective, String text, Instant now) {
        if (status != Status.COMPLETED) throw ApiException.conflict("Дождитесь заключения лаборатории");
        assessment = text.strip();
        assessedBy = detective;
        assessedAt = now;
    }

    public String assessment() { return assessment; }
    public Long assessedBy() { return assessedBy; }
    public Instant assessedAt() { return assessedAt; }
    public long caseId() { return caseId; }
    public Evidence evidence() { return evidence; }
    public TaskItem task() { return task; }
    public long initiatedBy() { return initiatedBy; }
    public String number() { return number; }
    public String analysisType() { return analysisType; }
    public String questions() { return questions; }
    public Status status() { return status; }
    public Instant createdAt() { return createdAt; }
}
