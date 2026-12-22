package ru.casebook.dims.lab;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import ru.casebook.dims.domain.EntityId;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "lab_results")
public class LabResult extends EntityId {
    private long labRequestId;
    private long analystId;
    private String conclusion;
    private String resultText;
    private Instant completedAt;

    protected LabResult() {}

    LabResult(long labRequestId, long analystId, String conclusion, String resultText, Instant completedAt) {
        this.labRequestId = labRequestId;
        this.analystId = analystId;
        this.conclusion = conclusion;
        this.resultText = resultText;
        this.completedAt = completedAt;
    }

    public long labRequestId() { return labRequestId; }
    public long analystId() { return analystId; }
    public String conclusion() { return conclusion; }
    public String resultText() { return resultText; }
    public Instant completedAt() { return completedAt; }
}
