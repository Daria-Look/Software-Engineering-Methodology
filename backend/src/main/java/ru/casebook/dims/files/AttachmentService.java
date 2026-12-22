package ru.casebook.dims.files;

import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Transactional(propagation = Propagation.MANDATORY)
public class AttachmentService {
    private final AttachmentRepository files;
    private final FileStorageService storage;
    private final Clock clock;

    public AttachmentService(AttachmentRepository files, FileStorageService storage, Clock clock) {
        this.files = files;
        this.storage = storage;
        this.clock = clock;
    }

    public enum Owner { EVIDENCE, TASK, LAB_RESULT, REPORT }

    public record FileInfo(long id, String name, String type, long size, String sha256, long uploadedBy, Instant uploadedAt) {}

    public List<FileInfo> save(Owner kind, long ownerId, long actorId, List<MultipartFile> input) {
        if (input == null || input.isEmpty()) return List.of();
        if (kind == Owner.REPORT || input.size() > 5) throw ApiException.invalid("За один раз можно приложить до пяти файлов");
        return input.stream().map(file -> {
            var upload = storage.upload(file);
            return files.save(new Attachment(kind, ownerId, upload.name(), upload.type(), upload.stored(),
                    actorId, clock.instant())).info();
        }).toList();
    }

    public FileInfo report(long id, long actorId, String name, String type, byte[] contents) {
        return files.save(new Attachment(Owner.REPORT, id, name, type, storage.report(contents), actorId, clock.instant())).info();
    }

    public Map<Long, List<FileInfo>> list(Owner owner, Collection<Long> ids) {
        if (ids.isEmpty()) return Map.of();
        var rows = switch (owner) {
            case EVIDENCE -> files.findByEvidenceIdInOrderById(ids);
            case TASK -> files.findByTaskIdInOrderById(ids);
            case LAB_RESULT -> files.findByLabResultIdInOrderById(ids);
            case REPORT -> files.findByReportIdInOrderById(ids);
        };
        return rows.stream().collect(Collectors.groupingBy(key(owner), Collectors.mapping(Attachment::info, Collectors.toList())));
    }

    public ResponseEntity<Resource> download(Owner owner, long ownerId, long fileId) {
        var file = files.findById(fileId).filter(f -> Objects.equals(key(owner).apply(f), ownerId))
                .orElseThrow(() -> ApiException.missing("Вложение не найдено"));
        var info = file.info();
        var content = new FileSystemResource(storage.verified(file));
        return ResponseEntity.ok().contentLength(info.size()).contentType(MediaType.parseMediaType(info.type()))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(info.name(), StandardCharsets.UTF_8).build().toString())
                .cacheControl(CacheControl.noStore()).body(content);
    }

    private Function<Attachment, Long> key(Owner owner) {
        return switch (owner) {
            case EVIDENCE -> Attachment::evidenceId;
            case TASK -> Attachment::taskId;
            case LAB_RESULT -> Attachment::labResultId;
            case REPORT -> Attachment::reportId;
        };
    }
}
