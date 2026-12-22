package ru.casebook.dims.evidence;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Size;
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
class EvidenceController {
    private static final String COLLECTION = "/cases/{caseId}/evidence";
    private final EvidenceService service;

    EvidenceController(EvidenceService service) {
        this.service = service;
    }

    record Item(long id, long caseId, String inventoryNumber, String title, Evidence.Type type, String description,
                Priority importance, Evidence.Status status, Instant foundAt, String location, Coordinates coordinates,
                long createdBy, Instant createdAt, long version, List<FileInfo> files) {
        static Item of(Evidence e, List<FileInfo> files) {
            return new Item(e.id(), e.caseId(), e.inventoryNumber(), e.title(), e.type(), e.description(),
                    e.importance(), e.status(), e.foundAt(), e.location(), e.coordinates(), e.createdBy(),
                    e.createdAt(), e.version(), files);
        }
    }

    @GetMapping(COLLECTION)
    List<Item> list(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                    @RequestParam(defaultValue = "") @Size(max = 250) String q) {
        return service.search(actor, caseId, q);
    }

    @GetMapping("/field/evidence")
    List<Item> own(@AuthenticationPrincipal Actor actor) {
        return service.fieldNotes(actor);
    }

    @GetMapping(COLLECTION + "/{id}")
    Item detail(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id) {
        return service.detail(actor, caseId, id);
    }

    @PostMapping(value = COLLECTION, consumes = MediaType.APPLICATION_JSON_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Item create(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @Valid @RequestBody EvidenceRequest request) {
        return service.create(actor, caseId, request, List.of());
    }

    @PostMapping(value = COLLECTION, consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    Item register(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                  @Valid @RequestPart EvidenceRequest request,
                  @RequestPart(required = false) List<MultipartFile> files) {
        return service.create(actor, caseId, request, files);
    }

    @PutMapping(value = COLLECTION + "/{id}", consumes = MediaType.APPLICATION_JSON_VALUE)
    Item update(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                @RequestBody @Valid EvidenceRequest request) {
        return service.update(actor, caseId, id, request, List.of());
    }

    @PutMapping(value = COLLECTION + "/{id}", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    Item replace(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id,
                 @RequestPart @Valid EvidenceRequest request, @RequestPart(required = false) List<MultipartFile> files) {
        return service.update(actor, caseId, id, request, files);
    }

    @GetMapping(COLLECTION + "/{id}/history")
    List<EvidenceVersionRepository.Revision> history(@AuthenticationPrincipal Actor actor,
                                                     @PathVariable long caseId, @PathVariable long id) {
        return service.history(actor, caseId, id);
    }

    @GetMapping(COLLECTION + "/{id}/files/{fileId}")
    ResponseEntity<Resource> download(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                                      @PathVariable long id, @PathVariable long fileId) {
        return service.download(actor, caseId, id, fileId);
    }
}
