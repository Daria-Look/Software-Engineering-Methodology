package ru.casebook.dims.lab;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.files.AttachmentService.FileInfo;
import ru.casebook.dims.task.TaskItem;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api")
class LabRequestController {
    private static final String COLLECTION = "/cases/{caseId}/labs";
    private final LabRequestService service;
    private final SubstanceCatalog catalog;

    LabRequestController(LabRequestService service, SubstanceCatalog catalog) {
        this.service = service;
        this.catalog = catalog;
    }

    record Create(@Positive @NotNull Long evidenceId, @NotBlank @Size(max = 80) String analysisType,
                  @NotBlank @Size(max = 12000) String questions, @NotNull Instant deadline,
                  @Positive Long analystId) {}
    record Accept(@NotNull Long version) {}
    record Conclusion(@NotNull Long version, @NotBlank @Size(max = 100000) String conclusion,
                      @Size(max = 100000) String resultText) {}
    record Result(long id, long analystId, String conclusion, String resultText, Instant completedAt,
                  List<FileInfo> files) {}
    record AssessmentInput(@NotNull Long version, @NotBlank @Size(max = 100000) String text) {}
    record Assessment(String text, long authorId, String authorName, Instant updatedAt) {}
    record Item(long id, String number, long caseId, String caseNumber, String caseTitle, boolean caseClosed,
                long evidenceId, String inventoryNumber, String evidenceTitle, String evidenceDescription,
                List<FileInfo> evidenceFiles, long taskId, TaskItem.Status taskStatus, Long analystId, String analystName,
                long initiatedBy, String analysisType, String questions, Instant deadline, Instant createdAt,
                LabRequest.Status status, long version, Result result, Assessment assessment) {}

    @GetMapping("/labs/substances")
    List<SubstanceCatalog.Entry> substances(@AuthenticationPrincipal Actor actor) {
        actor.require(Role.LAB_ANALYST);
        return catalog.entries();
    }

    @GetMapping("/labs")
    List<Item> list(@AuthenticationPrincipal Actor actor, @RequestParam(required = false) Long caseId) {
        return service.list(actor, caseId);
    }

    @PostMapping(COLLECTION)
    @ResponseStatus(HttpStatus.CREATED)
    Item create(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @RequestBody @Valid Create input) {
        return service.create(actor, caseId, input);
    }

    @PutMapping(COLLECTION + "/{id}/accept")
    Item accept(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @RequestBody @Valid Accept input) {
        return service.accept(actor, caseId, id, input.version());
    }

    @PostMapping(value = COLLECTION + "/{id}/result", consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Item result(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @RequestBody @Valid Conclusion request) {
        return service.finish(actor, caseId, id, request, List.of());
    }

    @PostMapping(value = COLLECTION + "/{id}/result", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Item deliver(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                 @RequestPart @Valid Conclusion request, @RequestPart(required = false) List<MultipartFile> files) {
        return service.finish(actor, caseId, id, request, files);
    }

    @PutMapping(COLLECTION + "/{id}/assessment")
    Item assess(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @RequestBody @Valid AssessmentInput input) {
        return service.assess(actor, caseId, id, input);
    }

    @GetMapping(COLLECTION + "/{id}/files/{fileId}")
    ResponseEntity<Resource> download(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                                      @PathVariable long id, @PathVariable long fileId,
                                      @RequestParam(defaultValue = "false") boolean evidence) {
        return service.download(actor, caseId, id, fileId, evidence);
    }
}
