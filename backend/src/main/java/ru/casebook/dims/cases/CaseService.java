package ru.casebook.dims.cases;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.api.PageResult;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.auth.UserRepository;
import ru.casebook.dims.domain.Priority;
import ru.casebook.dims.notification.NotificationService;

import java.time.Clock;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.cases.CaseController.*;

@Service
@Transactional(readOnly = true)
class CaseService {
    private final CaseRepository cases;
    private final UserRepository users;
    private final CaseAccess access;
    private final AuditService audit;
    private final NotificationService notices;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    CaseService(CaseRepository cases, UserRepository users, CaseAccess access, AuditService audit,
                NotificationService notices, ApplicationEventPublisher events, Clock clock) {
        this.cases = cases;
        this.users = users;
        this.access = access;
        this.audit = audit;
        this.notices = notices;
        this.events = events;
        this.clock = clock;
    }

    Registry list(Actor actor, String query, Priority priority, Long owner, CaseFile.Status status, int page, int size) {
        actor.require(DETECTIVE, INSPECTOR, ASSISTANT);
        var term = query.strip();
        var rank = priority == null ? null : priority.name();
        var results = cases.search(actor.id(), term, rank, owner, status == null ? null : status.name(),
                PageResult.request(page, size));
        var ids = results.getContent().stream().map(CaseFile::responsibleUserId).collect(Collectors.toSet());
        var owners = users.findAllById(ids).stream().collect(Collectors.toMap(UserAccount::id, Function.identity()));
        var rows = results.map(file -> row(file, owners.get(file.responsibleUserId())));
        var counts = new HashMap<String, Long>();
        cases.totals(actor.id(), term, rank, owner).forEach(t -> counts.put(t.getStatus(), t.getTotal()));
        return new Registry(PageResult.from(rows), counts);
    }

    PageResult<SearchResult> search(Actor actor, String query, int page, int size) {
        actor.require(DETECTIVE, INSPECTOR, ASSISTANT);
        var request = PageResult.request(page, size);
        var hits = cases.materials(actor.id(), query.strip(), size, request.getOffset());
        long total = hits.get(0).getTotal();
        if (request.getOffset() >= total) return new PageResult<>(List.of(), page, size, total);
        var items = hits.stream().map(hit -> new SearchResult(hit.getCaseId(), hit.getCaseNumber(),
                hit.getCaseTitle(), hit.getKind(), hit.getId(), hit.getLabel(), hit.getExcerpt(), hit.isRelated())).toList();
        return new PageResult<>(items, page, size, total);
    }

    List<Employee> owners(Actor actor) {
        actor.require(DETECTIVE, INSPECTOR, ASSISTANT);
        return cases.owners(actor.id()).stream().map(Employee::of).toList();
    }

    List<Employee> staff(Actor actor) {
        actor.require(DETECTIVE, INSPECTOR);
        return users.findByStatusOrderByFullName(UserAccount.Status.ACTIVE).stream()
                .filter(u -> u.role() != ADMIN).map(Employee::of).toList();
    }

    CaseView get(Actor actor, long id) {
        actor.require(DETECTIVE, INSPECTOR, ASSISTANT, AGENT);
        var file = access.read(actor, id);
        if (actor.role() == AGENT) {
            return new FieldBrief(file.id(), file.number(), file.title(), file.status(),
                    file.priority(), file.openedAt(), file.description());
        }
        return detail(file);
    }

    @Transactional
    public Detail create(Actor actor, CaseRequest request) {
        actor.require(DETECTIVE, INSPECTOR);
        validateOwner(request.responsibleUserId());
        var file = cases.save(new CaseFile(request, actor.id(), clock.instant()));
        Set<Long> participants = new TreeSet<>();
        participants.add(actor.id());
        participants.add(request.responsibleUserId());
        if (request.memberIds() != null) participants.addAll(request.memberIds());
        grant(actor, file, participants);
        events.publishEvent(new CaseOpened(file.id()));
        audit.record(actor.id(), "CASE_CREATED", "CASE", file.id(),
                Map.of("number", file.number(), "members", participants));
        return detail(file);
    }

    @Transactional
    public Detail update(Actor actor, long id, CaseRequest request) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.edit(actor, id);
        file.checkVersion(request.version());
        validateOwner(request.responsibleUserId());
        if (request.memberIds() != null && !request.memberIds().isEmpty()) {
            if (actor.role() != DETECTIVE || actor.id() != file.responsibleUserId()) throw ApiException.forbidden();
            grant(actor, file, request.memberIds());
        }
        if (!access.hasAccess(request.responsibleUserId(), id)) {
            throw ApiException.invalid("Сначала предоставьте ответственному допуск к делу");
        }
        file.update(request, clock.instant());
        audit.record(actor.id(), "CASE_UPDATED", "CASE", id);
        events.publishEvent(new MaterialChanged(id));
        cases.flush();
        return detail(file);
    }

    @Transactional
    public Detail transition(Actor actor, long id, StatusChange request) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.lock(actor, id);
        file.checkVersion(request.version());
        var pending = cases.workload(id);
        if (request.status() == CaseFile.Status.CLOSED && !request.confirmPending()
                && pending.getTasks() + pending.getLabs() > 0) {
            throw new ApiException(HttpStatus.CONFLICT, "UNFINISHED_WORK", "Остались незавершённые поручения или экспертизы",
                    Map.of("tasks", pending.getTasks(), "labs", pending.getLabs()));
        }
        var previous = file.status();
        file.transition(request.status(), actor.id(), clock.instant());
        if (previous == CaseFile.Status.CLOSED) events.publishEvent(new CaseReopened(actor.id(), id));
        audit.record(actor.id(), "CASE_STATUS_CHANGED", "CASE", id, Map.of("from", previous, "to", file.status()));
        events.publishEvent(new MaterialChanged(id));
        cases.flush();
        return detail(file);
    }

    private void grant(Actor actor, CaseFile file, Set<Long> ids) {
        var selected = users.findAllById(ids);
        if (selected.size() != ids.size() || selected.stream().anyMatch(u -> !u.active() || u.role() == ADMIN)) {
            throw ApiException.invalid("Проверьте список участников дела");
        }
        for (long userId : ids) {
            if (access.hasAccess(userId, file.id())) continue;
            access.grant(file.id(), userId, actor.id());
            if (userId == actor.id()) continue;
            audit.record(actor.id(), "MEMBER_ADDED", "CASE", file.id(), Map.of("userId", userId));
            notices.send(userId, "CASE_ACCESS", "CASE", file.id(), file.id(), "Вам открыт доступ к делу № " + file.number());
        }
    }

    private void validateOwner(long id) {
        var owner = access.user(id);
        if (!owner.active() || (owner.role() != DETECTIVE && owner.role() != INSPECTOR)) {
            throw ApiException.invalid("Ответственным может быть детектив или инспектор");
        }
    }

    private Detail detail(CaseFile file) {
        var members = access.members(file.id()).stream().map(Employee::of).toList();
        var pending = cases.workload(file.id());
        return new Detail(row(file, access.user(file.responsibleUserId())), file.description(), file.createdBy(),
                file.closedAt(), file.closedBy(), file.version(), members, pending.getTasks(), pending.getLabs(),
                pending.getAllTasks(), pending.getAllLabs(), pending.getEvidence());
    }

    private Row row(CaseFile file, UserAccount owner) {
        return new Row(file.id(), file.number(), file.title(), file.status(), file.priority(), file.openedAt(),
                Employee.of(owner), file.category());
    }
}
