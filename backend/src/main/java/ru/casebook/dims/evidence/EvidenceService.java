package ru.casebook.dims.evidence;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.task.TaskRepository;

import java.time.Clock;
import java.util.List;
import java.util.Map;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.evidence.EvidenceController.Item;
import static ru.casebook.dims.files.AttachmentService.Owner.EVIDENCE;

@Service
@Transactional(readOnly = true)
class EvidenceService {
    private final EvidenceRepository evidence;
    private final EvidenceVersionRepository versions;
    private final AttachmentService attachments;
    private final TaskRepository tasks;
    private final CaseAccess access;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    EvidenceService(EvidenceRepository evidence, EvidenceVersionRepository versions, AttachmentService attachments,
                    TaskRepository tasks, CaseAccess access, AuditService audit, ApplicationEventPublisher events, Clock clock) {
        this.evidence = evidence;
        this.versions = versions;
        this.attachments = attachments;
        this.tasks = tasks;
        this.access = access;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    List<Item> search(Actor actor, long caseId, String term) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, AGENT);
        access.read(actor, caseId);
        checkAssignment(actor, caseId);
        return items(evidence.search(caseId, term.strip(), actor.role() == AGENT ? actor.id() : null));
    }

    List<Item> fieldNotes(Actor actor) {
        actor.require(AGENT);
        return items(evidence.fieldNotes(actor.id()));
    }

    Item detail(Actor actor, long caseId, long id) {
        return items(List.of(visible(actor, caseId, id))).get(0);
    }

    @Transactional
    public Item create(Actor actor, long caseId, EvidenceRequest request, List<MultipartFile> files) {
        actor.require(DETECTIVE, ASSISTANT, AGENT);
        access.edit(actor, caseId);
        checkAssignment(actor, caseId);
        if (request.clientRequestId() != null) {
            var previous = evidence.findByCreatedByAndClientRequestId(actor.id(), request.clientRequestId());
            if (previous.isPresent()) {
                var item = previous.get();
                if (item.caseId() != caseId) throw ApiException.conflict("Номер запроса уже использован");
                return items(List.of(item)).get(0);
            }
        }
        var now = clock.instant();
        var item = evidence.save(new Evidence(caseId, actor.id(), request, now));
        versions.save(new EvidenceVersion(item, 1, actor.id(), now));
        var stored = attachments.save(EVIDENCE, item.id(), actor.id(), files);
        audit.record(actor.id(), "EVIDENCE_CREATED", "EVIDENCE", item.id(), Map.of("caseId", caseId, "files", stored.size()));
        events.publishEvent(new MaterialChanged(caseId));
        return Item.of(item, stored);
    }

    @Transactional
    public Item update(Actor actor, long caseId, long id, EvidenceRequest request, List<MultipartFile> files) {
        actor.require(DETECTIVE, ASSISTANT, AGENT);
        access.edit(actor, caseId);
        var item = visible(actor, caseId, id);
        item.checkVersion(request.version());
        var previous = item.description();
        item.update(request, clock.instant());
        if (!previous.equals(item.description())) {
            versions.save(new EvidenceVersion(item, versions.lastRevision(id) + 1, actor.id(), clock.instant()));
        }
        var stored = attachments.save(EVIDENCE, id, actor.id(), files);
        audit.record(actor.id(), "EVIDENCE_UPDATED", "EVIDENCE", id, Map.of("caseId", caseId, "files", stored.size()));
        events.publishEvent(new MaterialChanged(caseId));
        evidence.flush();
        return items(List.of(item)).get(0);
    }

    List<EvidenceVersionRepository.Revision> history(Actor actor, long caseId, long id) {
        visible(actor, caseId, id);
        return versions.findByEvidenceIdOrderByRevisionDesc(id);
    }

    ResponseEntity<Resource> download(Actor actor, long caseId, long id, long fileId) {
        visible(actor, caseId, id);
        return attachments.download(EVIDENCE, id, fileId);
    }

    private Evidence visible(Actor actor, long caseId, long id) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, AGENT);
        access.read(actor, caseId);
        checkAssignment(actor, caseId);
        return evidence.findByCaseIdAndId(caseId, id).filter(e -> actor.role() != AGENT || actor.id() == e.createdBy())
                .orElseThrow(() -> ApiException.missing("Улика не найдена"));
    }

    private void checkAssignment(Actor actor, long caseId) {
        if (actor.role() == AGENT && !tasks.assigned(caseId, actor.id())) throw ApiException.forbidden();
    }

    private List<Item> items(List<Evidence> found) {
        var files = attachments.list(EVIDENCE, found.stream().map(Evidence::id).toList());
        return found.stream().map(item -> Item.of(item, files.getOrDefault(item.id(), List.of()))).toList();
    }
}
