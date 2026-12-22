package ru.casebook.dims.evidence;

import jakarta.persistence.*;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.domain.Coordinates;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.domain.Versioned;

import java.time.Instant;

@Entity
@Table(name = "evidence")
public class Evidence extends Versioned {
    public enum Type { MATERIAL, DIGITAL, BIOLOGICAL, CHEMICAL, DOCUMENT, TESTIMONY }
    public enum Status { REGISTERED, UNDER_EXAMINATION, EXAMINED }

    private long caseId;
    private long createdBy;
    private String inventoryNumber;
    private String title;
    @Enumerated(EnumType.STRING)
    private Type type;
    private String description;
    @Enumerated(EnumType.STRING)
    private Priority importance;
    @Enumerated(EnumType.STRING)
    private Status status = Status.REGISTERED;
    private Instant foundAt;
    private String location;
    @Embedded
    private Coordinates coordinates;
    private String clientRequestId;
    private Instant createdAt;
    private Instant updatedAt;

    protected Evidence() {}

    Evidence(long caseId, long creator, EvidenceRequest request, Instant now) {
        this.caseId = caseId;
        this.createdBy = creator;
        this.clientRequestId = request.clientRequestId();
        this.createdAt = now;
        update(request, now);
    }

    @PrePersist
    void register() {
        inventoryNumber = "У-" + id();
    }

    void update(EvidenceRequest request, Instant now) {
        checkEditable();
        title = request.title().strip();
        description = request.description().strip();
        type = request.type();
        importance = request.importance();
        foundAt = request.foundAt();
        location = request.location().strip();
        coordinates = request.coordinates();
        updatedAt = now;
    }

    void checkEditable() {
        if (status == Status.UNDER_EXAMINATION) throw ApiException.conflict("Улика на экспертизе. Дождитесь заключения.");
    }

    public void startExamination(Instant now) {
        checkEditable();
        status = Status.UNDER_EXAMINATION;
        updatedAt = now;
    }

    public void examined(Instant now) {
        if (status != Status.UNDER_EXAMINATION) throw ApiException.conflict("Улика не находится на экспертизе");
        status = Status.EXAMINED;
        updatedAt = now;
    }

    public long caseId() { return caseId; }
    public long createdBy() { return createdBy; }
    public String inventoryNumber() { return inventoryNumber; }
    public String title() { return title; }
    public Type type() { return type; }
    public String description() { return description; }
    public Priority importance() { return importance; }
    public Status status() { return status; }
    public Instant foundAt() { return foundAt; }
    public String location() { return location; }
    public Coordinates coordinates() { return coordinates; }
    public Instant createdAt() { return createdAt; }
}
