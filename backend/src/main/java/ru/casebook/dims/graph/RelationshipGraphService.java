package ru.casebook.dims.graph;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.evidence.EvidenceRepository;
import ru.casebook.dims.materials.MaterialService;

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
    private final MaterialService materials;
    private final EvidenceRepository evidence;
    private final CaseAccess access;
    private final AuditService audit;
    private final Clock clock;

    RelationshipGraphService(GraphRepository graphs, RelationshipRepository relationships,
                             HypothesisRepository hypotheses, MaterialService materials, EvidenceRepository evidence,
                             CaseAccess access, AuditService audit, Clock clock) {
        this.graphs = graphs;
        this.relationships = relationships;
        this.hypotheses = hypotheses;
        this.materials = materials;
        this.evidence = evidence;
        this.access = access;
        this.audit = audit;
        this.clock = clock;
    }

    public Graph view(Actor actor, long caseId, Type type, String q, int page) {
        actor.require(DETECTIVE);
        var file = access.read(actor, caseId);
        return slice(nodes(actor, file), analysis(actor, caseId), type, q, page);
    }

    public Analysis analysis(Actor actor, long caseId) {
        actor.require(DETECTIVE, INSPECTOR);
        var file = access.read(actor, caseId);
        if (actor.role() == INSPECTOR && !file.closed()) throw ApiException.forbidden();
        var graph = graphs.findByCaseId(caseId);
        var edges = relationships.findByGraphIdOrderById(graph.id()).stream().map(Relationship::view).toList();
        return new Analysis(graph.version(), theories(caseId), edges);
    }

    @Transactional
    public Analysis save(Actor actor, long caseId, Command command) {
        actor.require(DETECTIVE);
        var file = access.edit(actor, caseId);
        var graph = graphs.findByCaseId(caseId);
        var nodes = nodes(actor, file);
        if (graph.version() != command.expectedVersion()) {
            var current = slice(nodes, analysis(actor, caseId), null, "", 0);
            throw new ApiException(HttpStatus.CONFLICT, "GRAPH_CHANGED",
                    "Граф изменился. Проверьте связи по актуальной версии.", Map.of("graph", current));
        }
        var input = command.hypothesis();
        if (command.relationships().isEmpty() && input == null) throw ApiException.invalid("Добавьте связь или гипотезу");
        var references = nodes.stream().map(Node::ref).collect(Collectors.toSet());
        var existing = relationships.findByGraphIdOrderById(graph.id());
        var facts = checkedFacts(input, existing);
        var identities = new HashSet<EdgeKey>();
        existing.stream().map(Relationship::view).forEach(e ->
                identities.add(new EdgeKey(e.source(), e.target(), e.relationshipType())));
        var newIds = new ArrayList<Long>();
        for (var edge : command.relationships()) {
            if (edge.source().equals(edge.target())) throw ApiException.invalid("Выберите два разных объекта");
            if (!references.contains(edge.source()) || !references.contains(edge.target())) {
                throw ApiException.invalid("Оба объекта должны принадлежать этому делу");
            }
            if (!identities.add(new EdgeKey(edge.source(), edge.target(), edge.relationshipType()))) {
                throw ApiException.conflict("Между этими объектами уже есть такая связь");
            }
            if ((edge.factRole() != null) != (input != null)) {
                throw ApiException.invalid("Для связи с гипотезой укажите, подтверждает она её или опровергает");
            }
            var saved = relationships.save(new Relationship(graph.id(), edge, actor.id(), clock.instant()));
            newIds.add(saved.id());
            if (edge.factRole() != null) facts.put(saved.id(), edge.factRole());
        }
        if (input != null) saveTheory(actor, caseId, input, facts);
        graph.advance(clock.instant());
        audit.record(actor.id(), "GRAPH_UPDATED", "GRAPH", graph.id(), Map.of("caseId", caseId, "relationships", newIds));
        graphs.flush();
        return analysis(actor, caseId);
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

    private void saveTheory(Actor actor, long caseId, HypothesisInput input, Map<Long, FactRole> facts) {
        Hypothesis hypothesis;
        if (input.id() == null) {
            if (input.status() != null && input.status() != State.DRAFT) {
                throw ApiException.invalid("Новая гипотеза сохраняется как черновик");
            }
            hypothesis = new Hypothesis(caseId, actor.id(), clock.instant());
        } else {
            hypothesis = hypotheses.findByCaseIdAndId(caseId, input.id())
                    .orElseThrow(() -> ApiException.missing("Гипотеза не найдена"));
            hypothesis.checkVersion(input.version());
        }
        hypothesis.revise(input, facts);
        hypotheses.save(hypothesis);
        audit.record(actor.id(), input.id() == null ? "HYPOTHESIS_CREATED" : "HYPOTHESIS_UPDATED",
                "HYPOTHESIS", hypothesis.id(), Map.of("caseId", caseId));
    }

    private List<Theory> theories(long caseId) {
        return hypotheses.findByCaseIdOrderById(caseId).stream().map(Hypothesis::view).toList();
    }

    private List<Node> nodes(Actor actor, CaseFile file) {
        var result = new ArrayList<Node>();
        result.add(new Node(new Ref(Type.CASE, file.id()), file.title(), file.description(), file.version()));
        var context = materials.load(actor, file.id());
        var names = new HashMap<Long, String>();
        for (var person : context.people()) {
            names.put(person.id(), person.fullName());
            var detail = person.roleInCase() + (person.description() == null ? "" : ". " + person.description());
            result.add(new Node(new Ref(Type.PERSON, person.id()), person.fullName(), detail, person.version()));
        }
        for (var item : evidence.findByCaseIdOrderByFoundAtDescIdDesc(file.id())) {
            result.add(new Node(new Ref(Type.EVIDENCE, item.id()), item.title(),
                    item.inventoryNumber() + ". " + item.description(), item.version()));
        }
        for (var scene : context.scenes()) {
            result.add(new Node(new Ref(Type.LOCATION, scene.id()), scene.address(), scene.description(), scene.version()));
        }
        for (var interview : context.interviews()) {
            result.add(new Node(new Ref(Type.INTERVIEW, interview.id()), "Опрос. " + names.get(interview.personId()),
                    interview.transcript(), interview.version()));
        }
        for (var hypothesis : theories(file.id())) {
            result.add(new Node(new Ref(Type.HYPOTHESIS, hypothesis.id()), hypothesis.title(),
                    hypothesis.description(), hypothesis.version()));
        }
        return result;
    }

    private Graph slice(List<Node> nodes, Analysis analysis, Type type, String query, int page) {
        if (page < 0) throw ApiException.invalid("Проверьте номер страницы");
        var term = query.strip().toLowerCase(Locale.ROOT);
        var found = nodes.stream().filter(n -> type == null || n.ref().type() == type)
                .filter(n -> term.isEmpty() || n.label().toLowerCase(Locale.ROOT).contains(term)
                        || n.detail().toLowerCase(Locale.ROOT).contains(term)).toList();
        var visible = found.stream().skip((long) page * LIMIT).limit(LIMIT).toList();
        var ids = visible.stream().map(Node::ref).collect(Collectors.toSet());
        var edges = analysis.relationships().stream()
                .filter(e -> ids.contains(e.source()) && ids.contains(e.target())).toList();
        return new Graph(analysis.version(), visible, edges, found.size(), page, LIMIT);
    }
}
