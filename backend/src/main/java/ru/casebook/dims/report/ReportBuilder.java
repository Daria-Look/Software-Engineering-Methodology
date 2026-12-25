package ru.casebook.dims.report;

import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.auth.Role;
import ru.casebook.dims.auth.UserAccount;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.evidence.Evidence;
import ru.casebook.dims.evidence.EvidenceRepository;
import ru.casebook.dims.graph.Graph;
import ru.casebook.dims.graph.RelationshipGraphService;
import ru.casebook.dims.lab.*;
import ru.casebook.dims.materials.MaterialService;
import ru.casebook.dims.materials.Materials;
import ru.casebook.dims.task.TaskRepository;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.*;
import java.util.function.Function;
import java.util.stream.Collectors;

import static ru.casebook.dims.report.ReportController.*;
import static ru.casebook.dims.report.ReportDocument.*;

@Component
class ReportBuilder {
    private final CaseAccess access;
    private final MaterialService materials;
    private final EvidenceRepository evidence;
    private final LabRequestRepository labs;
    private final LabResultRepository results;
    private final TaskRepository tasks;
    private final RelationshipGraphService graph;

    ReportBuilder(CaseAccess access, MaterialService materials, EvidenceRepository evidence, LabRequestRepository labs,
                  LabResultRepository results, TaskRepository tasks, RelationshipGraphService graph) {
        this.access = access;
        this.materials = materials;
        this.evidence = evidence;
        this.labs = labs;
        this.results = results;
        this.tasks = tasks;
        this.graph = graph;
    }

    private record Event(Instant when, String heading, String body) {}

    ReportDocument build(Actor actor, CaseFile file, Options options) {
        if (!StringUtils.hasText(file.title()) || !StringUtils.hasText(file.description()) || file.openedAt() == null
                || file.priority() == null || file.status() == null || file.responsibleUserId() <= 0) {
            throw ApiException.invalid("Перед составлением отчёта заполните обязательные поля дела");
        }
        var context = materials.load(actor, file.id());
        var sections = new ArrayList<Section>();
        var events = new ArrayList<Event>();
        var pending = new ArrayList<String>();
        var responsible = access.user(file.responsibleUserId()).fullName();
        var opened = DateTimeFormatter.ofPattern("dd.MM.yyyy").withZone(ZoneOffset.UTC).format(file.openedAt());
        String status = switch (file.status()) {
            case NEW -> "Новое";
            case IN_PROGRESS -> "В работе";
            case CLOSED -> "Закрыто";
        };
        String priority = switch (file.priority()) {
            case HIGH -> "Высокий";
            case MEDIUM -> "Средний";
            case LOW -> "Низкий";
        };
        sections.add(new Section(file.title(), List.of("Открыто " + opened + ". Статус — " + status.toLowerCase(Locale.ROOT)
                + ". Приоритет — " + priority.toLowerCase(Locale.ROOT) + ". Ответственный — " + responsible + ".",
                file.description())));
        var names = access.members(file.id()).stream().map(UserAccount::fullName).toList();
        sections.add(new Section("Следственная группа", List.of(String.join(", ", names))));
        var people = context.people().stream().map(p -> p.fullName() + " — " + p.roleInCase()
                + (p.description() == null || p.description().isBlank() ? "" : ". " + p.description())).toList();
        sections.add(new Section("Участники дела", people.isEmpty() ? List.of("Участники не указаны") : people));

        var byId = context.people().stream().collect(Collectors.toMap(Materials.Participant::id, Materials.Participant::fullName));
        for (var scene : context.scenes()) {
            events.add(new Event(scene.observedAt(), "Места происшествия", scene.address() + "\n" + scene.description()));
        }
        for (var interview : context.interviews()) {
            events.add(new Event(interview.interviewedAt(), "Протоколы опросов",
                    byId.get(interview.personId()) + "\n" + interview.transcript()));
        }
        var items = evidence.findByCaseIdOrderByFoundAtDescIdDesc(file.id());
        for (var item : items) {
            events.add(new Event(item.foundAt(), "Улики", evidenceText(item)));
        }
        var requests = labs.findByCaseIdOrderById(file.id());
        var findings = results.findByLabRequestIdIn(requests.stream().map(LabRequest::id).toList()).stream()
                .collect(Collectors.toMap(LabResult::labRequestId, Function.identity()));
        for (var request : requests) {
            var finding = findings.get(request.id());
            String result = "Данные ожидаются";
            if (finding == null) {
                pending.add(request.number());
            } else {
                result = "Лаборант — " + access.user(finding.analystId()).fullName() + "\n" + finding.conclusion()
                        + (finding.resultText().isBlank() ? "" : "\n" + finding.resultText());
            }
            events.add(new Event(finding == null ? request.createdAt() : finding.completedAt(), "Экспертизы",
                    request.number() + ". " + request.analysisType() + " по улике " + request.evidence().inventoryNumber()
                            + "\n" + request.questions() + "\n" + result));
            if (request.assessedBy() != null) {
                var author = access.user(request.assessedBy()).fullName();
                events.add(new Event(request.assessedAt(), "Заключения детектива",
                        request.number() + ". " + author + "\n" + request.assessment()));
            }
        }
        for (var task : tasks.findByCaseIdOrderById(file.id())) {
            if (!task.reviewRequired() || task.submittedAt() == null) continue;
            var text = task.failureReason() == null ? task.resultText() : "Не выполнено. " + task.failureReason();
            events.add(new Event(task.submittedAt(), "Результаты поручений", task.number() + ". " + task.title() + "\n" + text));
        }
        appendEvents(sections, events, options.template());
        if (items.isEmpty()) sections.add(new Section("Улики", List.of("Улики не зарегистрированы")));
        if (requests.isEmpty()) sections.add(new Section("Экспертизы", List.of("Запросов нет")));
        var theories = actor.role() == Role.DETECTIVE || file.closed()
                ? describeHypotheses(graph.analysis(actor, file.id())) : List.<String>of();
        if (!theories.isEmpty()) sections.add(new Section("Гипотезы", theories));
        return ReportDocument.create("Итоговый отчёт по делу № " + file.number(), options, sections, pending, !theories.isEmpty());
    }

    private String evidenceText(Evidence evidence) {
        var where = evidence.location();
        if (evidence.coordinates() != null) {
            where += " (" + evidence.coordinates().latitude() + ", " + evidence.coordinates().longitude() + ")";
        }
        return evidence.inventoryNumber() + ". " + evidence.title() + "\n" + where + "\n" + evidence.description();
    }

    private List<String> describeHypotheses(Graph.Analysis analysis) {
        if (analysis.hypotheses().isEmpty()) return List.of();
        var names = analysis.subjects().stream().collect(Collectors.toMap(Graph.Subject::ref, Graph.Subject::label));
        var edges = analysis.relationships().stream().collect(Collectors.toMap(Graph.Edge::id, Function.identity()));
        var descriptions = new ArrayList<String>();
        for (var hypothesis : analysis.hypotheses()) {
            var text = new StringBuilder(hypothesisText(hypothesis));
            for (var fact : hypothesis.facts()) {
                var link = edges.get(fact.relationshipId());
                if (link == null || !names.containsKey(link.source()) || !names.containsKey(link.target())) {
                    throw ApiException.conflict("Состав связей изменился. Обновите предпросмотр.");
                }
                text.append(fact.role() == Graph.FactRole.SUPPORTS ? "\nПодтверждает — " : "\nОпровергает — ")
                        .append(names.get(link.source())).append(" (").append(link.relationshipType())
                        .append(") → ").append(names.get(link.target()));
            }
            descriptions.add(text.toString());
        }
        return descriptions;
    }

    private String hypothesisText(Graph.Theory hypothesis) {
        var status = switch (hypothesis.status()) {
            case DRAFT -> "Черновик";
            case ACTIVE -> "На проверке";
            case CONFIRMED -> "Подтверждена";
            case REJECTED -> "Опровергнута";
        };
        return hypothesis.title() + " (" + status + ")\n" + hypothesis.description();
    }

    private void appendEvents(List<Section> sections, List<Event> events, Template template) {
        events.sort(Comparator.comparing(Event::when, Comparator.nullsLast(Comparator.naturalOrder())));
        var items = new LinkedHashMap<String, List<String>>();
        for (var event : events) {
            boolean chronological = template == Template.CHRONOLOGY;
            var key = chronological ? "Хронология" : event.heading();
            var prefix = chronological ? event.heading() + ". " : "";
            if (event.when() != null) prefix += date(event.when()) + "\n";
            items.computeIfAbsent(key, k -> new ArrayList<>()).add(prefix + event.body());
        }
        items.forEach((name, values) -> sections.add(new Section(name, values)));
    }
}
