package ru.casebook.dims.report;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;

@Entity
@Table(name = "reports")
class Report extends Versioned {
    enum Status { DRAFT, APPROVED }

    private long caseId;
    private long authorId;
    private Long approvedBy;
    private String number;
    private String title;
    @Enumerated(EnumType.STRING)
    private Status status = Status.DRAFT;
    private Instant generatedAt;
    private Instant approvedAt;
    private String fileHash;
    private boolean includesHypotheses;

    protected Report() {}

    Report(long caseId, long authorId, String title, Instant now, boolean includesHypotheses) {
        this.caseId = caseId;
        this.authorId = authorId;
        this.title = title;
        generatedAt = now;
        this.includesHypotheses = includesHypotheses;
    }

    @PrePersist
    void register() {
        number = "О-" + id();
    }

    void approve(String sha256) {
        if (status != Status.DRAFT) throw new IllegalStateException("Report already approved");
        status = Status.APPROVED;
        approvedAt = generatedAt;
        approvedBy = authorId;
        fileHash = sha256;
    }

    long authorId() { return authorId; }
    String number() { return number; }
    String title() { return title; }
    Instant approvedAt() { return approvedAt; }
    String fileHash() { return fileHash; }
    boolean includesHypotheses() { return includesHypotheses; }
}
