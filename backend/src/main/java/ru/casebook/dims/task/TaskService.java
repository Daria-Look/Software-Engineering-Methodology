package ru.casebook.dims.task;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.core.io.Resource;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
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
import ru.casebook.dims.files.AttachmentService;
import ru.casebook.dims.notification.NotificationService;

import java.time.Clock;
import java.time.Instant;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.files.AttachmentService.Owner.TASK;
import static ru.casebook.dims.task.TaskController.*;

@Service
@Transactional
public class TaskService {
    private final TaskRepository tasks;
    private final CaseRepository cases;
    private final UserRepository users;
    private final CaseAccess access;
    private final AttachmentService attachments;
    private final NotificationService notices;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    TaskService(TaskRepository tasks, CaseRepository cases, UserRepository users, CaseAccess access,
                AttachmentService attachments, NotificationService notices, AuditService audit,
                ApplicationEventPublisher events, Clock clock) {
        this.tasks = tasks;
        this.cases = cases;
        this.users = users;
        this.access = access;
        this.attachments = attachments;
        this.notices = notices;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<Item> list(Actor actor, Long caseId) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, AGENT);
        if (caseId != null) access.read(actor, caseId);
        return items(tasks.visible(actor.id(), caseId, actor.role() == AGENT));
    }

    public Item assign(Actor actor, long caseId, Create input) {
        actor.require(DETECTIVE, ASSISTANT);
        var file = access.edit(actor, caseId);
        access.participant(caseId, input.assigneeId(), AGENT, ASSISTANT);
        var now = clock.instant();
        validateDeadline(input.deadline(), file, now);
        var task = tasks.save(new TaskItem(caseId, actor.id(), input.assigneeId(), input.title(), input.description(),
                input.priority(), input.deadline(), true, now));
        audit.record(actor.id(), "TASK_ASSIGNED", "TASK", task.id(), Map.of("assigneeId", input.assigneeId()));
        notify(task, input.assigneeId(), "Вам назначено поручение");
        return items(List.of(task)).get(0);
    }

    public Item execute(Actor actor, long caseId, long id, Command command, List<MultipartFile> files) {
        actor.require(DETECTIVE, ASSISTANT, AGENT);
        var file = access.edit(actor, caseId);
        var task = visible(actor, caseId, id);
        task.checkVersion(command.version());
        var now = clock.instant();
        var action = command.action();
        boolean submission = action == Action.SUBMIT || action == Action.FAIL;
        if (!submission && files != null && !files.isEmpty()) throw ApiException.invalid("Приложите файлы к результату");
        if (action == Action.START || submission) {
            if (task.assigneeId() != actor.id()) throw ApiException.forbidden();
        } else {
            actor.require(DETECTIVE, ASSISTANT);
            if ((action == Action.REVIEW || action == Action.ACCEPT || action == Action.REWORK)
                    && task.assigneeId() == actor.id()) throw ApiException.forbidden();
        }
        var previousAssignee = task.assigneeId();
        switch (action) {
            case START -> task.start(actor.id(), now);
            case SUBMIT -> task.submit(command.text(), command.coordinates(), now);
            case FAIL -> task.fail(command.text(), command.coordinates(), now);
            case REVIEW -> task.review(actor.id(), now);
            case REWORK, ACCEPT -> task.decide(action == Action.ACCEPT, command.text(), actor.id(), now);
            case CANCEL -> task.cancel(now);
            case REASSIGN -> {
                if (command.assigneeId() == null) throw ApiException.invalid("Выберите исполнителя");
                access.participant(caseId, command.assigneeId(), AGENT, ASSISTANT);
                task.reassign(command.assigneeId(), now);
            }
            case EXTEND_DEADLINE -> {
                validateDeadline(command.deadline(), file, now);
                task.extend(command.deadline(), now);
            }
        }
        if (submission) attachments.save(TASK, id, actor.id(), files);
        if (action == Action.ACCEPT) events.publishEvent(new MaterialChanged(caseId));
        audit.record(actor.id(), "TASK_" + action, "TASK", id,
                Map.of("status", task.status(), "assigneeId", task.assigneeId(), "deadline", task.deadline().toString()));
        tasks.flush();
        var recipients = new HashSet<Long>();
        recipients.add(previousAssignee);
        recipients.add(task.assigneeId());
        recipients.add(task.createdBy());
        if (submission) {
            access.active(caseId, DETECTIVE).forEach(u -> recipients.add(u.id()));
        }
        recipients.remove(actor.id());
        for (long userId : recipients) {
            if (access.hasAccess(userId, caseId)) notify(task, userId, message(action));
        }
        return items(List.of(task)).get(0);
    }

    @Scheduled(fixedDelayString = "${dims.deadline-interval}")
    public void checkDeadlines() {
        var now = clock.instant();
        for (var task : tasks.due(TaskItem.TIMED, now, PageRequest.of(0, 100))) {
            var file = cases.lock(task.caseId()).orElseThrow();
            if (file.closed() || !task.checkDeadline(now)) continue;
            audit.record(null, "TASK_OVERDUE", "TASK", task.id());
            var recipients = new HashSet<Long>();
            recipients.add(task.createdBy());
            recipients.add(file.responsibleUserId());
            if (task.assigneeId() != null) recipients.add(task.assigneeId());
            else access.active(task.caseId(), LAB_ANALYST).forEach(user -> recipients.add(user.id()));
            for (long userId : recipients) {
                if (access.hasAccess(userId, task.caseId())) notify(task, userId, "Истёк срок поручения");
            }
        }
    }

    @Transactional(readOnly = true)
    public ResponseEntity<Resource> download(Actor actor, long caseId, long id, long fileId) {
        actor.require(DETECTIVE, ASSISTANT, INSPECTOR, AGENT);
        access.read(actor, caseId);
        visible(actor, caseId, id);
        return attachments.download(TASK, id, fileId);
    }

    private void notify(TaskItem task, long userId, String text) {
        notices.send(userId, "TASK_" + task.status(), task.reviewRequired() ? "TASK" : "LAB_TASK",
                task.id(), task.caseId(), text + " «" + task.title() + "»");
    }

    private String message(Action action) {
        return switch (action) {
            case START -> "Взято в работу";
            case SUBMIT -> "Получен результат";
            case FAIL -> "Не выполнено";
            case REASSIGN -> "Сменился исполнитель";
            case EXTEND_DEADLINE -> "Продлён срок";
            case CANCEL -> "Поручение отменено";
            case REVIEW -> "Началась проверка";
            case REWORK -> "Нужна доработка";
            case ACCEPT -> "Результат принят";
        };
    }

    private TaskItem visible(Actor actor, long caseId, long id) {
        return tasks.findByCaseIdAndId(caseId, id).filter(TaskItem::reviewRequired)
                .filter(t -> actor.role() != AGENT || t.assigneeId() == actor.id())
                .orElseThrow(() -> ApiException.missing("Поручение не найдено"));
    }

    private void validateDeadline(Instant deadline, CaseFile file, Instant now) {
        if (deadline == null || !deadline.isAfter(now) || deadline.isBefore(file.openedAt())) {
            throw ApiException.invalid("Укажите будущий срок после открытия дела");
        }
    }

    private List<Item> items(List<TaskItem> rows) {
        var files = attachments.list(TASK, rows.stream().map(TaskItem::id).toList());
        var people = users.findAllById(rows.stream().map(TaskItem::assigneeId).distinct().toList()).stream()
                .collect(Collectors.toMap(UserAccount::id, UserAccount::fullName));
        var byCase = cases.findAllById(rows.stream().map(TaskItem::caseId).distinct().toList()).stream()
                .collect(Collectors.toMap(CaseFile::id, Function.identity()));
        return rows.stream().map(t -> {
            var file = byCase.get(t.caseId());
            return new Item(t.id(), t.caseId(), file.number(), file.title(), file.closed(), t.number(), t.title(),
                    t.description(), t.priority(), t.status(), t.assigneeId(), people.get(t.assigneeId()), t.createdBy(),
                    t.deadline(), t.submittedAt(), t.resultText(), t.failureReason(), t.reviewComment(), t.reviewedBy(),
                    t.coordinates(), t.version(), files.getOrDefault(t.id(), List.of()));
        }).toList();
    }
}
