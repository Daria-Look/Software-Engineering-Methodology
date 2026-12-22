package ru.casebook.dims.graph;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.time.Instant;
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

    interface SceneMatch {
        long getId();
        String getAddress();
        Instant getObservedAt();
        boolean isByCoordinates();
    }

    @Query(value = """
            select s.id, s.address, s.observed_at as "observedAt",
                   e.latitude is not null and s.latitude is not null as "byCoordinates"
            from evidence e
            join incident_scenes s on s.case_id = e.case_id
            join relationship_graphs g on g.case_id = e.case_id
            where e.case_id = :caseId and e.id = :evidenceId
              and case when e.latitude is not null and s.latitude is not null
                       then (e.latitude, e.longitude) = (s.latitude, s.longitude)
                       else lower(regexp_replace(trim(e.location), '[[:space:]]+', ' ', 'g'))
                          = lower(regexp_replace(trim(s.address), '[[:space:]]+', ' ', 'g'))
                  end
              and not exists (
                  select 1 from relationships r where r.graph_id = g.id and (
                      (r.source_type = 'EVIDENCE' and r.source_id = e.id and r.target_type = 'LOCATION' and r.target_id = s.id)
                   or (r.source_type = 'LOCATION' and r.source_id = s.id and r.target_type = 'EVIDENCE' and r.target_id = e.id)))
            order by "byCoordinates" desc, s.observed_at desc nulls last, s.id
            limit 5
            """, nativeQuery = true)
    List<SceneMatch> sceneMatches(long caseId, long evidenceId);
}
