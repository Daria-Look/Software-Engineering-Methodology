package ru.casebook.dims.materials;

import jakarta.persistence.*;
import ru.casebook.dims.domain.Versioned;

import java.math.BigDecimal;
import java.time.Instant;

@Entity
@Table(name = "interviews")
class Interview extends Versioned {
    private long caseId;
    private long personId;
    private long interviewerId;
    private Instant interviewedAt;
    private String transcript;
    @Column(precision = 5, scale = 4)
    private BigDecimal credibility;

    protected Interview() {}

    Interview(long caseId, long interviewerId, Materials.InterviewInput input) {
        this.caseId = caseId;
        this.interviewerId = interviewerId;
        update(input);
    }

    void update(Materials.InterviewInput input) {
        personId = input.personId();
        interviewedAt = input.interviewedAt();
        transcript = input.transcript().strip();
        credibility = input.credibility();
    }

    Materials.Statement view() {
        return new Materials.Statement(id(), personId, interviewerId, interviewedAt, transcript, credibility, version());
    }
}
