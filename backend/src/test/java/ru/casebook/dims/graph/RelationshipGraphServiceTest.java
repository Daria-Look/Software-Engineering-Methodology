package ru.casebook.dims.graph;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import ru.casebook.dims.api.ApiException;
import ru.casebook.dims.audit.AuditService;
import ru.casebook.dims.auth.Actor;
import ru.casebook.dims.cases.CaseAccess;
import ru.casebook.dims.cases.CaseFile;
import ru.casebook.dims.cases.MaterialChanged;

import java.math.BigDecimal;
import java.util.List;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import static ru.casebook.dims.Fixtures.*;
import static ru.casebook.dims.auth.Role.*;
import static ru.casebook.dims.domain.Priority.HIGH;
import static ru.casebook.dims.graph.Graph.*;

class RelationshipGraphServiceTest {
    private final GraphRepository graphs = mock();
    private final RelationshipRepository relationships = mock();
    private final HypothesisRepository hypotheses = mock();
    private final CaseAccess access = mock();
    private final AuditService audit = mock();
    private final ApplicationEventPublisher events = mock();
    private final RelationshipGraphService service = new RelationshipGraphService(graphs, relationships, hypotheses,
            access, audit, events, CLOCK);
    private final Actor detective = actor(1, DETECTIVE);
    private final Ref evidence = new Ref(Type.EVIDENCE, 2L);
    private final Ref task = new Ref(Type.TASK, 3L);
    private final NewEdge edge = new NewEdge(evidence, task, "Получена при осмотре", BigDecimal.ONE, HIGH, null);

    @BeforeEach
    void prepare() {
        var graph = persisted(new RelationshipGraph(9, NOW), 7);
        when(graphs.findByCaseId(9)).thenReturn(graph);
        GraphRepository.Label first = mock();
        GraphRepository.Label second = mock();
        when(first.ref()).thenReturn(evidence);
        when(second.ref()).thenReturn(task);
        when(graphs.subjects(9)).thenReturn(List.of(first, second));
    }

    @Test
    void requiresAFilterAboveTwoHundredNodesAndReturnsOnlyVisibleEdges() {
        when(graphs.countNodes(9, "", "")).thenReturn(201);
        var large = service.view(detective, 9, null, "", 0);
        assertThat(large.total()).isEqualTo(201);
        assertThat(large.nodes()).isEmpty();
        verifyNoInteractions(relationships);
        GraphRepository.Node node = mock();
        when(node.ref()).thenReturn(evidence);
        when(graphs.countNodes(9, "EVIDENCE", "След")).thenReturn(1);
        when(graphs.nodes(9, "EVIDENCE", "След", 200, 0)).thenReturn(List.of(node));
        var stored = persisted(new Relationship(7, edge, 1, NOW), 8);
        when(relationships.findByGraphIdOrderById(7)).thenReturn(List.of(stored));
        var filtered = service.view(detective, 9, Type.EVIDENCE, " След ", 0);
        assertThat(filtered.nodes()).extracting(Node::ref).containsExactly(evidence);
        assertThat(filtered.relationships()).isEmpty();
        assertThatThrownBy(() -> service.view(detective, 9, null, "", -1)).isInstanceOf(ApiException.class);
    }

    @Test
    void suggestsScenesOnlyToDetectivesOnOpenCases() {
        CaseFile file = mock();
        when(access.read(detective, 9)).thenReturn(file);
        GraphRepository.SceneMatch scene = mock();
        when(graphs.sceneMatches(9, 2)).thenReturn(List.of(scene));
        assertThat(service.sceneMatches(detective, 9, 2)).containsExactly(scene);
        when(file.closed()).thenReturn(true);
        assertThat(service.sceneMatches(detective, 9, 2)).isEmpty();
        assertThatThrownBy(() -> service.sceneMatches(actor(4, INSPECTOR), 9, 2)).isInstanceOf(ApiException.class);
        verify(graphs).sceneMatches(9, 2);
    }

    @Test
    void inspectorCanInspectHypothesesOnlyAfterClosure() {
        var inspector = actor(4, INSPECTOR);
        CaseFile file = mock();
        when(access.read(inspector, 9)).thenReturn(file);
        assertThatThrownBy(() -> service.analysis(inspector, 9)).isInstanceOf(ApiException.class);
        verifyNoInteractions(hypotheses);
        when(file.closed()).thenReturn(true);
        assertThat(service.analysis(inspector, 9).subjects()).extracting(Subject::ref).containsExactly(evidence, task);
        assertThatThrownBy(() -> service.view(inspector, 9, null, "", 0)).isInstanceOf(ApiException.class);
    }

    @Test
    void bindsANewRelationshipToADraft() {
        var fact = new NewEdge(evidence, task, "Получена при осмотре", BigDecimal.ONE, HIGH, FactRole.SUPPORTS);
        var draft = new HypothesisInput(null, null, "Дубликат ключа", "Следов взлома нет",
                BigDecimal.ONE, State.DRAFT, List.of());
        when(relationships.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Relationship.class), 8));
        when(hypotheses.save(any())).thenAnswer(call -> persisted(call.getArgument(0, Hypothesis.class), 5));
        service.save(detective, 9, new Command(0L, List.of(fact), draft));
        verify(relationships).save(argThat(r -> r.view().target().equals(task)));
        verify(hypotheses).save(argThat(h -> h.view().facts().equals(List.of(new Fact(8L, FactRole.SUPPORTS)))));
        verify(graphs).flush();
        verify(events).publishEvent(new MaterialChanged(9));
    }

    @Test
    void rejectsTheEntireChangeBeforeWritingAnyRow() {
        var duplicate = new NewEdge(evidence, task, " получена ПРИ осмотре ", BigDecimal.ONE, HIGH, null);
        var foreign = new NewEdge(task, new Ref(Type.LAB, 20L), "Подтверждена", BigDecimal.ONE, HIGH, null);
        var loop = new NewEdge(task, task, "Повтор", BigDecimal.ONE, HIGH, null);
        for (var invalid : List.of(duplicate, foreign, loop)) {
            var command = new Command(0L, List.of(edge, invalid), null);
            assertThatThrownBy(() -> service.save(detective, 9, command)).isInstanceOf(ApiException.class);
        }
        var outdated = new Command(1L, List.of(edge), null);
        assertThatThrownBy(() -> service.save(detective, 9, outdated)).hasMessageContaining("Граф изменился");
        verify(relationships, never()).save(any());
        verify(graphs, never()).flush();
        verifyNoInteractions(audit, hypotheses);
    }
}
