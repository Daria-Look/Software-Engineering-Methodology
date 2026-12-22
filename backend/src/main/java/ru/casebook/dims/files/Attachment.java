package ru.casebook.dims.files;

import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import org.hibernate.annotations.Immutable;
import ru.casebook.dims.domain.EntityId;

import java.time.Instant;

@Entity
@Immutable
@Table(name = "attachments")
class Attachment extends EntityId {
    private Long evidenceId;
    private Long taskId;
    private Long labResultId;
    private Long reportId;
    private String fileName;
    private String fileType;
    private long fileSize;
    private String storagePath;
    private String sha256;
    private long uploadedBy;
    private Instant uploadedAt;

    protected Attachment() {}

    Attachment(AttachmentService.Owner owner, long ownerId, String name, String contentType,
               FileStorageService.Stored stored, long actor, Instant now) {
        switch (owner) {
            case EVIDENCE -> evidenceId = ownerId;
            case TASK -> taskId = ownerId;
            case LAB_RESULT -> labResultId = ownerId;
            case REPORT -> reportId = ownerId;
        }
        fileName = name;
        fileType = contentType;
        fileSize = stored.size();
        storagePath = stored.relativePath();
        sha256 = stored.sha256();
        uploadedBy = actor;
        uploadedAt = now;
    }

    AttachmentService.FileInfo info() {
        return new AttachmentService.FileInfo(id(), fileName, fileType, fileSize, sha256, uploadedBy, uploadedAt);
    }

    Long evidenceId() { return evidenceId; }
    Long taskId() { return taskId; }
    Long labResultId() { return labResultId; }
    Long reportId() { return reportId; }
    String storagePath() { return storagePath; }
}
