package ru.casebook.dims.graph;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.MaterialChanged;

import java.time.Clock;
import java.util.*;
import java.util.stream.Collectors;

import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.graph.Graph.*;

@Service
@Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
public class RelationshipGraphService {
    private static final int LIMIT = 200;

    private final GraphRepository graphs;
    private final RelationshipRepository relationships;
    private final HypothesisRepository hypotheses;
    private final CaseAccess access;
    private final AuditService audit;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    RelationshipGraphService(GraphRepository graphs, RelationshipRepository relationships,
                             HypothesisRepository hypotheses, CaseAccess access, AuditService audit,
                             ApplicationEventPublisher events, Clock clock) {
        this.graphs = graphs;
        this.relationships = relationships;
        this.hypotheses = hypotheses;
        this.access = access;
        this.audit = audit;
        this.events = events;
        this.clock = clock;
    }

    public Graph view(Actor actor, long caseId, Type type, String q, int page) {
        actor.require(DETECTIVE);
        access.read(actor, caseId);
        if (page < 0) throw ApiException.invalid("Проверьте номер страницы");
        var graph = graphs.findByCaseId(caseId);
        var kind = type == null ? "" : type.name();
        var term = q.strip();
        int total = graphs.countNodes(caseId, kind, term);
        if (total > LIMIT && type == null && term.isEmpty()) {
            return new Graph(graph.version(), List.of(), List.of(), total, 0, LIMIT);
        }
        var visible = graphs.nodes(caseId, kind, term, LIMIT, (long) page * LIMIT).stream()
                .map(n -> new Node(n.ref(), n.getLabel(), n.getDetail(), n.getVersion())).toList();
        var ids = visible.stream().map(Node::ref).collect(Collectors.toSet());
        var edges = relationships.findByGraphIdOrderById(graph.id()).stream().map(Relationship::view)
                .filter(e -> ids.contains(e.source()) && ids.contains(e.target())).toList();
        return new Graph(graph.version(), visible, edges, total, page, LIMIT);
    }

    List<GraphRepository.SceneMatch> sceneMatches(Actor actor, long caseId, long evidenceId) {
        actor.require(DETECTIVE);
        if (access.read(actor, caseId).closed()) return List.of();
        return graphs.sceneMatches(caseId, evidenceId);
    }

    public Analysis analysis(Actor actor, long caseId) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.read(actor, caseId);
        if (actor.role() == INSPECTOR && !file.closed()) throw ApiException.forbidden();
        var graph = graphs.findByCaseId(caseId);
        var edges = relationships.findByGraphIdOrderById(graph.id()).stream().map(Relationship::view).toList();
        var subjects = graphs.subjects(caseId).stream().map(n -> new Subject(n.ref(), n.getLabel())).toList();
        return new Analysis(graph.version(), theories(caseId), edges, subjects);
    }

    @Transactional
    public Analysis save(Actor actor, long caseId, Command command) {
        actor.require(DETECTIVE);
        access.edit(actor, caseId);
        var graph = graphs.findByCaseId(caseId);
        if (graph.version() != command.expectedVersion()) {
            var current = view(actor, caseId, null, "", 0);
            throw new ApiException(HttpStatus.CONFLICT, "GRAPH_CHANGED",
                    "Граф изменился. Проверьте связи по актуальной версии.", Map.of("graph", current));
        }
        var input = command.hypothesis();
        if (command.relationships().isEmpty() && input == null) throw ApiException.invalid("Добавьте связь или гипотезу");
        var references = graphs.subjects(caseId).stream().map(GraphRepository.Label::ref).collect(Collectors.toSet());
        var existing = relationships.findByGraphIdOrderById(graph.id());
        var facts = checkedFacts(input, existing);
        checkEdges(command, references, existing);
        var hypothesis = input == null ? null : prepareTheory(actor, caseId, input);
        var newIds = new ArrayList<Long>();
        for (var edge : command.relationships()) {
            var saved = relationships.save(new Relationship(graph.id(), edge, actor.id(), clock.instant()));
            newIds.add(saved.id());
            if (edge.factRole() != null) facts.put(saved.id(), edge.factRole());
        }
        if (hypothesis != null) {
            hypothesis.revise(input, facts);
            hypotheses.save(hypothesis);
            audit.record(actor.id(), input.id() == null ? "HYPOTHESIS_CREATED" : "HYPOTHESIS_UPDATED",
                    "HYPOTHESIS", hypothesis.id(), Map.of("caseId", caseId));
        }
        events.publishEvent(new MaterialChanged(caseId));
        audit.record(actor.id(), "GRAPH_UPDATED", "GRAPH", graph.id(), Map.of("caseId", caseId, "relationships", newIds));
        graphs.flush();
        return analysis(actor, caseId);
    }

    private void checkEdges(Command command, Set<Ref> references, List<Relationship> existing) {
        var identities = new HashSet<EdgeKey>();
        existing.stream().map(Relationship::view).forEach(e ->
                identities.add(new EdgeKey(e.source(), e.target(), e.relationshipType())));
        for (var edge : command.relationships()) {
            if (edge.source().equals(edge.target())) throw ApiException.invalid("Выберите два разных объекта");
            if (!references.contains(edge.source()) || !references.contains(edge.target())) {
                throw ApiException.invalid("Оба объекта должны принадлежать этому делу");
            }
            if (!identities.add(new EdgeKey(edge.source(), edge.target(), edge.relationshipType()))) {
                throw ApiException.conflict("Между этими объектами уже есть такая связь");
            }
            if ((edge.factRole() != null) != (command.hypothesis() != null)) {
                throw ApiException.invalid("Для связи с гипотезой укажите, подтверждает она её или опровергает");
            }
        }
    }

    private record EdgeKey(Ref source, Ref target, String type) {
        EdgeKey {
            type = type.strip().toLowerCase(Locale.ROOT);
        }
    }

    private Map<Long, FactRole> checkedFacts(HypothesisInput input, List<Relationship> existing) {
        var facts = new HashMap<Long, FactRole>();
        if (input == null) return facts;
        var ids = existing.stream().map(Relationship::id).collect(Collectors.toSet());
        for (var fact : input.facts()) {
            if (!ids.contains(fact.relationshipId())) throw ApiException.invalid("Связь не найдена в этом деле");
            if (facts.put(fact.relationshipId(), fact.role()) != null) {
                throw ApiException.invalid("Для одной связи можно указать только одно отношение к гипотезе");
            }
        }
        return facts;
    }

    private Hypothesis prepareTheory(Actor actor, long caseId, HypothesisInput input) {
        if (input.id() == null) {
            if (input.status() != null && input.status() != State.DRAFT) {
                throw ApiException.invalid("Новая гипотеза сохраняется как черновик");
            }
            return new Hypothesis(caseId, actor.id(), clock.instant());
        }
        var hypothesis = hypotheses.findByCaseIdAndId(caseId, input.id())
                .orElseThrow(() -> ApiException.missing("Гипотеза не найдена"));
        hypothesis.checkVersion(input.version());
        return hypothesis;
    }

    private List<Theory> theories(long caseId) {
        return hypotheses.findByCaseIdOrderById(caseId).stream().map(Hypothesis::view).toList();
    }

}
