package ru.casebook.dims.graph;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

interface GraphRepository extends JpaRepository<RelationshipGraph, Long> {
    RelationshipGraph findByCaseId(long caseId);

    interface Label {
        String getKind();
        long getId();
        String getLabel();

        default Graph.Ref ref() {
            return new Graph.Ref(Graph.Type.valueOf(getKind()), getId());
        }
    }

    interface Node extends Label {
        String getDetail();
        long getVersion();
    }

    String FILTER = """
            from graph_nodes where case_id = :caseId and (:kind = '' or kind = :kind)
            and (:term = '' or position(lower(:term) in lower(label)) > 0
                            or position(lower(:term) in lower(detail)) > 0)
            """;

    @Query(value = "select count(*) " + FILTER, nativeQuery = true)
    int countNodes(long caseId, String kind, String term);

    @Query(value = "select kind, id, label, detail, version " + FILTER +
            " order by position, id limit :size offset :start", nativeQuery = true)
    List<Node> nodes(long caseId, String kind, String term, int size, long start);

    @Query(value = """
            select kind, id, left(label, 250) as label from graph_nodes
            where case_id = :caseId order by position, id
            """, nativeQuery = true)
    List<Label> subjects(long caseId);
}
