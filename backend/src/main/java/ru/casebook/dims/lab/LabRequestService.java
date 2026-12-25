package ru.casebook.dims.lab;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.cases.CaseRepository;
import ru.casebook.dims.cases.MaterialChanged;
import ru.casebook.dims.evidence.EvidenceRepository;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.notification.NotificationService;
import ru.casebook.dims.task.TaskItem;
import ru.casebook.dims.task.TaskRepository;

import java.time.Clock;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.files.AttachmentService.Owner.*;
import static ru.casebook.dims.lab.LabRequestController.*;

@Service
@Transactional
class LabRequestService {
    private final LabRequestRepository requests;
    private final LabResultRepository results;
    private final EvidenceRepository evidence;
    private final TaskRepository tasks;
    private final CaseRepository cases;
    private final UserRepository users;
    private final CaseAccess access;
    private final AttachmentService attachments;
    private final AuditService audit;
    private final NotificationService notices;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    LabRequestService(LabRequestRepository requests, LabResultRepository results, EvidenceRepository evidence,
                      TaskRepository tasks, CaseRepository cases, UserRepository users, CaseAccess access,
                      AttachmentService attachments, AuditService audit, NotificationService notices,
                      ApplicationEventPublisher events, Clock clock) {
        this.requests = requests;
        this.results = results;
        this.evidence = evidence;
        this.tasks = tasks;
        this.cases = cases;
        this.users = users;
        this.access = access;
        this.attachments = attachments;
        this.audit = audit;
        this.notices = notices;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Item> list(Actor actor, Long caseId) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, LAB_ANALYST);
        if (caseId != null) access.read(actor, caseId);
        return items(actor, requests.visible(actor.id(), caseId, actor.role() == LAB_ANALYST));
    }

    public Item create(Actor actor, long caseId, Create input) {
        actor.require(DETECTIVE, ASSISTANT);
        if (input.analystId() != null) lockAnalyst(input.analystId());
        var file = access.edit(actor, caseId);
        var item = evidence.findByCaseIdAndId(caseId, input.evidenceId())
                .orElseThrow(() -> ApiException.missing("Улика не найдена"));
        var active = requests.findByEvidenceIdAndStatusNot(item.id(), LabRequest.Status.COMPLETED);
        if (active.isPresent()) {
            var existing = active.get();
            throw new ApiException(HttpStatus.CONFLICT, "ACTIVE_LAB", "Улика уже направлена на экспертизу",
                    Map.of("requestId", existing.id(), "number", existing.number()));
        }
        var now = clock.instant();
        if (!input.deadline().isAfter(now) || input.deadline().isBefore(file.openedAt())) {
            throw ApiException.invalid("Срок исследования должен быть в будущем");
        }
        var analysts = input.analystId() == null ? access.active(caseId, LAB_ANALYST)
                : List.of(access.participant(caseId, input.analystId(), LAB_ANALYST));
        if (analysts.isEmpty()) throw ApiException.invalid("К делу не допущен ни один лаборант");
        var task = tasks.save(new TaskItem(caseId, actor.id(), input.analystId(), input.analysisType(), input.questions(),
                item.importance(), input.deadline(), false, now));
        item.startExamination(now);
        var lab = requests.save(new LabRequest(item, task, actor.id(), input.analysisType(), input.questions(), now));
        for (var analyst : analysts) {
            notices.send(analyst.id(), "LAB_CREATED", "LAB", lab.id(), caseId, "Новая экспертиза № " + lab.number() + ". " + lab.analysisType());
        }
        audit.record(actor.id(), "LAB_CREATED", "LAB", lab.id(), Map.of("evidenceId", item.id(), "taskId", task.id()));
        events.publishEvent(new MaterialChanged(caseId));
        return response(actor, lab);
    }

    public Item accept(Actor actor, long caseId, long id, long version) {
        actor.require(LAB_ANALYST);
        lockAnalyst(actor.id());
        access.edit(actor, caseId);
        var lab = visible(actor, caseId, id);
        lab.checkVersion(version);
        lab.accept(actor.id(), clock.instant());
        audit.record(actor.id(), "LAB_ACCEPTED", "LAB", id);
        notifyInitiator(lab, "Запрос принят в работу");
        return response(actor, lab);
    }

    public Item finish(Actor actor, long caseId, long id, Conclusion input, List<MultipartFile> files) {
        actor.require(LAB_ANALYST);
        lockAnalyst(actor.id());
        access.edit(actor, caseId);
        var lab = visible(actor, caseId, id);
        lab.checkVersion(input.version());
        var now = clock.instant();
        var conclusion = input.conclusion().strip();
        lab.finish(actor.id(), conclusion, now);
        var result = results.save(new LabResult(id, actor.id(), conclusion,
                input.resultText() == null ? "" : input.resultText().strip(), now));
        attachments.save(LAB_RESULT, result.id(), actor.id(), files);
        audit.record(actor.id(), "LAB_COMPLETED", "LAB", id, Map.of("resultId", result.id(), "taskId", lab.task().id()));
        notifyInitiator(lab, "Получено заключение");
        events.publishEvent(new MaterialChanged(caseId));
        return response(actor, lab);
    }

    public Item assess(Actor actor, long caseId, long id, AssessmentInput input) {
        actor.require(DETECTIVE);
        access.edit(actor, caseId);
        var lab = visible(actor, caseId, id);
        lab.checkVersion(input.version());
        lab.assess(actor.id(), input.text(), clock.instant());
        audit.record(actor.id(), "LAB_ASSESSED", "LAB", id, Map.of("caseId", caseId, "version", input.version()));
        events.publishEvent(new MaterialChanged(caseId));
        return response(actor, lab);
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> download(Actor actor, long caseId, long id, long fileId, boolean fromEvidence) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, LAB_ANALYST);
        access.read(actor, caseId);
        var request = visible(actor, caseId, id);
        if (fromEvidence) return attachments.download(EVIDENCE, request.evidence().id(), fileId);
        var result = results.findByLabRequestId(id).orElseThrow(() -> ApiException.missing("Заключение не найдено"));
        return attachments.download(LAB_RESULT, result.id(), fileId);
    }

    // UserService takes the account lock before locking cases on an access change.
    private void lockAnalyst(long id) {
        users.lock(id).filter(u -> u.active() && u.role() == LAB_ANALYST)
                .orElseThrow(() -> ApiException.invalid("Сотрудник недоступен для экспертизы"));
    }

    private LabRequest visible(Actor actor, long caseId, long id) {
        return requests.findByCaseIdAndId(caseId, id)
                .filter(l -> actor.role() != LAB_ANALYST || l.task().assigneeId() == null || l.task().assigneeId() == actor.id())
                .orElseThrow(() -> ApiException.missing("Запрос на экспертизу не найден"));
    }

    private void notifyInitiator(LabRequest lab, String message) {
        if (access.hasAccess(lab.initiatedBy(), lab.caseId())) {
            notices.send(lab.initiatedBy(), "LAB_" + lab.status(), "LAB", lab.id(), lab.caseId(),
                    message + ". Экспертиза № " + lab.number());
        }
    }

    private Item response(Actor actor, LabRequest lab) {
        requests.flush();
        return items(actor, List.of(lab)).get(0);
    }

    private List<Item> items(Actor actor, List<LabRequest> rows) {
        if (rows.isEmpty()) return List.of();
        var byCase = cases.findAllById(rows.stream().map(LabRequest::caseId).distinct().toList()).stream()
                .collect(Collectors.toMap(CaseFile::id, Function.identity()));
        boolean canReadAssessment = actor.role() == DETECTIVE || actor.role() == INSPECTOR;
        var authors = rows.stream().flatMap(l -> Stream.of(l.task().assigneeId(), canReadAssessment ? l.assessedBy() : null))
                .filter(Objects::nonNull).distinct().toList();
        var names = users.findAllById(authors)
                .stream().collect(Collectors.toMap(UserAccount::id, UserAccount::fullName));
        var findings = results.findByLabRequestIdIn(rows.stream().map(LabRequest::id).toList()).stream()
                .collect(Collectors.toMap(LabResult::labRequestId, Function.identity()));
        var files = attachments.list(LAB_RESULT, findings.values().stream().map(LabResult::id).toList());
        var originals = attachments.list(EVIDENCE, rows.stream().map(l -> l.evidence().id()).toList());
        return rows.stream().map(l -> {
            var file = byCase.get(l.caseId());
            var task = l.task();
            var e = l.evidence();
            var r = findings.get(l.id());
            var result = r == null ? null : new Result(r.id(), r.analystId(), r.conclusion(), r.resultText(),
                    r.completedAt(), files.getOrDefault(r.id(), List.of()));
            var assessment = !canReadAssessment || l.assessedBy() == null ? null
                    : new Assessment(l.assessment(), l.assessedBy(), names.get(l.assessedBy()), l.assessedAt());
            return new Item(l.id(), l.number(), l.caseId(), file.number(), file.title(), file.closed(), e.id(),
                    e.inventoryNumber(), e.title(), e.description(), originals.getOrDefault(e.id(), List.of()),
                    task.id(), task.status(), task.assigneeId(), names.get(task.assigneeId()), l.initiatedBy(),
                    l.analysisType(), l.questions(), task.deadline(), l.createdAt(), l.status(), l.version(), result, assessment);
        }).toList();
    }
}
