package ru.casebook.dims.graph;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import ru.casebook.dims.cases.CaseOpened;
import ru.casebook.dims.cases.MaterialChanged;

import java.time.Clock;

@Component
class GraphRevision {
    private final GraphRepository graphs;
    private final Clock clock;

    GraphRevision(GraphRepository graphs, Clock clock) {
        this.graphs = graphs;
        this.clock = clock;
    }

    @EventListener
    void opened(CaseOpened opened) {
        graphs.save(new RelationshipGraph(opened.caseId(), clock.instant()));
    }

    @EventListener
    void changed(MaterialChanged change) {
        graphs.findByCaseId(change.caseId()).advance(clock.instant());
    }
}
