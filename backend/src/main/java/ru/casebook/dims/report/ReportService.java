package ru.casebook.dims.report;

import org.springframework.core.io.Resource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.notification.NotificationService;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.files.AttachmentService.Owner.REPORT;
import static ru.casebook.dims.report.ReportController.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
class ReportService {
    private final ReportRepository reports;
    private final ReportBuilder builder;
    private final CaseAccess access;
    private final UserRepository users;
    private final AttachmentService attachments;
    private final AuditService audit;
    private final NotificationService notices;
    private final Clock clock;

    ReportService(ReportRepository reports, ReportBuilder builder, CaseAccess access, UserRepository users,
                  AttachmentService attachments, AuditService audit, NotificationService notices, Clock clock) {
        this.reports = reports;
        this.builder = builder;
        this.access = access;
        this.users = users;
        this.attachments = attachments;
        this.audit = audit;
        this.notices = notices;
        this.clock = clock;
    }

    public List<Item> list(Actor actor, long caseId) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.read(actor, caseId);
        var visible = reports.findByCaseIdAndStatusOrderByIdDesc(caseId, Report.Status.APPROVED).stream()
                .filter(r -> visible(actor, file, r)).toList();
        var files = attachments.list(REPORT, visible.stream().map(Report::id).toList());
        var authors = users.findAllById(visible.stream().map(Report::authorId).distinct().toList()).stream()
                .collect(Collectors.toMap(UserAccount::id, UserAccount::fullName));
        return visible.stream().map(r -> new Item(r.id(), r.number(), r.title(), authors.get(r.authorId()),
                r.approvedAt(), verifiedFile(r, files))).toList();
    }

    public ReportDocument preview(Actor actor, long caseId, Options options) {
        actor.require(DETECTIVE, INSPECTOR);
        return builder.build(actor, access.read(actor, caseId), options);
    }

    @Transactional
    public Item approve(Actor actor, long caseId, Approval input) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.lock(actor, caseId);
        var document = builder.build(actor, file, input.options());
        if (!document.fingerprint().equals(input.fingerprint())) {
            throw new ApiException(HttpStatus.CONFLICT, "PREVIEW_CHANGED", "Материалы дела изменились. Обновите предпросмотр.");
        }
        if (!input.confirmPending() && !document.openLabs().isEmpty()) {
            throw new ApiException(HttpStatus.CONFLICT, "PENDING_LABS", "Не все экспертизы завершены",
                    Map.of("numbers", document.openLabs()));
        }
        var now = clock.instant();
        var report = reports.save(new Report(caseId, actor.id(), document.title(), now, document.includesHypotheses()));
        var author = access.user(actor.id()).fullName();
        var bytes = document.render(input.options().format(), report.number(), author, now);
        boolean html = input.options().format() == Format.HTML;
        var stored = attachments.report(report.id(), actor.id(), report.number() + (html ? ".html" : ".txt"),
                html ? "text/html;charset=UTF-8" : "text/plain;charset=UTF-8", bytes);
        report.approve(stored.sha256());
        audit.record(actor.id(), "REPORT_APPROVED", "REPORT", report.id(),
                Map.of("caseId", caseId, "fileHash", stored.sha256(), "pending", document.openLabs()));
        for (var user : access.active(caseId, DETECTIVE, INSPECTOR)) {
            if (user.role() == INSPECTOR && !file.closed() && document.includesHypotheses()) continue;
            notices.send(user.id(), "REPORT_APPROVED", "REPORT", report.id(), caseId,
                    "Утверждён отчёт № " + report.number() + " по делу " + file.number());
        }
        return new Item(report.id(), report.number(), document.title(), author, now, stored);
    }

    public ResponseEntity<Resource> download(Actor actor, long caseId, long id) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.read(actor, caseId);
        var report = reports.findByCaseIdAndIdAndStatus(caseId, id, Report.Status.APPROVED)
                .filter(r -> visible(actor, file, r)).orElseThrow(() -> ApiException.missing("Отчёт не найден"));
        var stored = verifiedFile(report, attachments.list(REPORT, List.of(id)));
        return attachments.download(REPORT, id, stored.id());
    }

    private AttachmentService.FileInfo verifiedFile(Report report, Map<Long, List<AttachmentService.FileInfo>> files) {
        var stored = files.getOrDefault(report.id(), List.of());
        if (stored.size() != 1 || !stored.get(0).sha256().equals(report.fileHash())) {
            throw ApiException.conflict("Не удалось подтвердить целостность отчёта");
        }
        return stored.get(0);
    }

    private boolean visible(Actor actor, CaseFile file, Report report) {
        return actor.role() == DETECTIVE || file.closed() || !report.includesHypotheses();
    }
}
