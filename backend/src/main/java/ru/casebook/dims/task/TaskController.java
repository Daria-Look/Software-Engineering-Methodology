package ru.casebook.dims.task;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.domain.Coordinates;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.files.AttachmentService.FileInfo;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api")
class TaskController {
    private static final String COLLECTION = "/cases/{caseId}/tasks";
    private final TaskService service;

    TaskController(TaskService service) {
        this.service = service;
    }

    record Create(@NotBlank @Size(max = 250) String title,
                  @NotBlank @Size(max = 12000) String description,
                  @NotNull @Positive Long assigneeId, @NotNull Priority priority, @NotNull Instant deadline) {}

    enum Action { START, SUBMIT, FAIL, REASSIGN, EXTEND_DEADLINE, CANCEL, REVIEW, REWORK, ACCEPT }

    record Command(@NotNull Action action, @NotNull Long version, Long assigneeId, Instant deadline,
                   @Size(max = 30000) String text, @Valid Coordinates coordinates) {}

    record Item(long id, long caseId, String caseNumber, String caseTitle, boolean caseClosed,
                String number, String title, String description, Priority priority, TaskItem.Status status,
                long assigneeId, String assigneeName, long createdBy, Instant deadline, Instant submittedAt,
                String resultText, String failureReason, String reviewComment, Long reviewedBy,
                Coordinates coordinates, long version, List<FileInfo> files) {}

    @GetMapping("/tasks")
    List<Item> list(@AuthenticationPrincipal Actor actor, @RequestParam(required = false) Long caseId) {
        return service.list(actor, caseId);
    }

    @PostMapping(COLLECTION)
    @ResponseStatus(HttpStatus.CREATED)
    Item create(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @Valid @RequestBody Create request) {
        return service.assign(actor, caseId, request);
    }

    @PostMapping(value = COLLECTION + "/{id}/commands", consumes = MediaType.APPLICATION_JSON_VALUE)
    Item execute(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                 @PathVariable long id, @Valid @RequestBody Command request) {
        return service.execute(actor, caseId, id, request, List.of());
    }

    @PostMapping(value = COLLECTION + "/{id}/commands", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Item submit(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @RequestPart @Valid Command request, @RequestPart(required = false) List<MultipartFile> files) {
        return service.execute(actor, caseId, id, request, files);
    }

    @GetMapping(COLLECTION + "/{id}/files/{fileId}")
    ResponseEntity<Resource> download(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                                      @PathVariable long id, @PathVariable long fileId) {
        return service.download(actor, caseId, id, fileId);
    }
}
