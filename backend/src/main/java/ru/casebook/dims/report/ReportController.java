package ru.casebook.dims.report;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.core.io.Resource;
import org.springframework.http.*;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.files.AttachmentService.FileInfo;

import java.time.Instant;
import java.util.List;

@RestController
@RequestMapping("/api/cases/{caseId}/reports")
class ReportController {
    private final ReportService service;

    ReportController(ReportService service) {
        this.service = service;
    }

    enum Format { HTML, TXT }
    enum Template { SECTIONS, CHRONOLOGY }

    record Options(@NotNull Format format, @NotNull Template template) {}
    record Approval(@NotNull @Valid Options options, @NotBlank String fingerprint, boolean confirmPending) {}
    record Item(long id, String number, String title, String author, Instant approvedAt, FileInfo file) {}

    @GetMapping
    List<Item> list(@AuthenticationPrincipal Actor actor, @PathVariable long caseId) {
        return service.list(actor, caseId);
    }

    @PostMapping("/preview")
    ReportDocument preview(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                           @RequestBody @Valid Options options) {
        return service.preview(actor, caseId, options);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    Item approve(@AuthenticationPrincipal Actor actor, @PathVariable long caseId,
                 @RequestBody @Valid Approval request) {
        return service.approve(actor, caseId, request);
    }

    @GetMapping("/{id}/file")
    ResponseEntity<Resource> download(@AuthenticationPrincipal Actor actor, @PathVariable long caseId, @PathVariable long id) {
        return service.download(actor, caseId, id);
    }
}
