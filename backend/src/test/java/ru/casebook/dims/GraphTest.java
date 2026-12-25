package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class GraphTest extends ApiTest {
    @Test
    void suggestsMatchingScenesWithoutAddingAnEdgeOrReadingOtherCases() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        var token = detective.token();
        var path = "/api/cases/" + investigation(detective, assistant);
        var other = "/api/cases/" + investigation(detective);
        var evidence = evidenceData();
        evidence.put("location", "Северный   вокзал");
        var id = create(path + "/evidence", token, evidence).get("id");
        var scenes = path + "/materials/scenes";
        var byName = Map.of("address", "СЕВЕРНЫЙ вокзал", "description", "Зал ожидания");
        create(other + "/materials/scenes", token, byName);
        var address = create(scenes, token, byName);
        var exact = create(scenes, token, Map.of("address", "Платформа 3", "description", "У выхода",
                "observedAt", "2024-02-01T10:01:00Z", "coordinates", evidence.get("coordinates")));
        create(scenes, token, Map.of("address", "Северный вокзал", "description", "Другой город",
                "coordinates", Map.of("latitude", 52, "longitude", -1)));

        var graph = path + "/graph";
        var query = "/graph/scene-matches?evidenceId=" + id;
        var matches = read(path + query, token);
        assertThat(matches.size()).isEqualTo(2);
        assertThat(matches.at("/0/id")).isEqualTo(exact.get("id"));
        assertThat(matches.at("/0/byCoordinates").asBoolean()).isTrue();
        assertThat(matches.at("/0/observedAt").asText()).isEqualTo("2024-02-01T10:01:00Z");
        assertThat(matches.at("/1/id")).isEqualTo(address.get("id"));
        assertThat(matches.at("/1/byCoordinates").asBoolean()).isFalse();
        assertThat(read(other + query, token)).isEmpty();
        call(get(path + query), assistant.token(), null, 403);
        call(get(path + query), employee(admin, "DETECTIVE").token(), null, 404);
        var before = read(graph, token);
        assertThat(before.path("relationships")).isEmpty();
        var reverse = Map.of("source", Map.of("type", "LOCATION", "id", exact.get("id")),
                "target", Map.of("type", "EVIDENCE", "id", id), "relationshipType", "Обнаружена улика",
                "confidence", 0.9, "importance", "HIGH");
        call(post(graph), token, Map.of("expectedVersion", before.get("version"), "relationships", List.of(reverse)), 200);
        var remaining = read(path + query, token);
        assertThat(remaining.size()).isOne();
        assertThat(remaining.at("/0/id")).isEqualTo(address.get("id"));
    }

    @Test
    void savesLinkedFactsAtomicallyAndChecksVisibilityAcrossReopening() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var inspector = employee(admin, "INSPECTOR");
        var assistant = employee(admin, "ASSISTANT");
        long id = investigation(detective, inspector, assistant);
        var path = "/api/cases/" + id;
        var graph = path + "/graph";
        assertThat(read(graph, detective.token()).get("version").asLong()).isZero();
        var e = create(path + "/evidence", assistant.token(), evidenceData());
        var person = create(path + "/materials/people", detective.token(), Map.of("fullName", "Генри", "roleInCase", "Владелец"));
        var owner = Map.of("type", "PERSON", "id", person.get("id"));
        var key = Map.of("type", "EVIDENCE", "id", e.get("id"));
        var edge = Map.of("source", owner, "target", key, "relationshipType", "Владеет",
                "confidence", 0.9, "importance", "HIGH", "factRole", "SUPPORTS");
        var hypothesis = new HashMap<String, Object>(Map.of("title", "Ключ принадлежит Генри",
                "description", "Свидетель узнал ключ", "facts", List.of(), "confidenceLevel", 0.85));
        var command = Map.of("expectedVersion", 2, "relationships", List.of(edge), "hypothesis", hypothesis);
        call(post(graph), assistant.token(), command, 403);
        call(post(graph), detective.token(), Map.of("expectedVersion", 2, "relationships", List.of(edge)), 400);
        hypothesis.put("status", "CONFIRMED");
        call(post(graph), detective.token(), command, 400);
        hypothesis.remove("status");
        var saved = call(post(graph), detective.token(), command, 200);
        assertThat(saved.get("version").asLong()).isEqualTo(3);
        assertThat(saved.at("/subjects/1/label").asText()).isEqualTo("Генри");
        assertThat(saved.at("/subjects/2/ref/type").asText()).isEqualTo("EVIDENCE");
        assertThat(saved.at("/hypotheses/0/status").asText()).isEqualTo("DRAFT");
        assertThat(saved.at("/hypotheses/0/facts/0/relationshipId")).isEqualTo(saved.at("/relationships/0/id"));
        var hits = search("Генри", detective);
        assertThat(hits.path("total").asInt()).isEqualTo(3);
        assertThat(hits.at("/items/2/kind").asText()).isEqualTo("EVIDENCE");
        assertThat(hits.at("/items/2/excerpt").asText()).isEqualTo("Владеет · Генри");
        assertThat(hits.at("/items/2/related").asBoolean()).isTrue();
        assertThat(call(get("/api/cases/search").param("q", "Владеет"), detective.token(), null, 200)
                .path("total").asInt()).isEqualTo(2);
        for (var user : List.of(assistant, inspector)) {
            assertThat(search("Генри", user).path("total").asInt()).isOne();
        }
        var stale = call(post(graph), detective.token(), command, 409);
        assertThat(stale.at("/details/graph/nodes").size()).isEqualTo(4);
        var filtered = read(graph + "?type=PERSON", detective.token());
        assertThat(filtered.get("nodes").size()).isOne();
        assertThat(filtered.get("relationships").size()).isZero();
        hypothesis.put("id", saved.at("/hypotheses/0/id"));
        hypothesis.put("version", 0);
        hypothesis.put("status", "ACTIVE");
        var fact = Map.of("relationshipId", saved.at("/relationships/0/id"), "role", "SUPPORTS");
        hypothesis.put("facts", List.of(fact, fact));
        call(post(graph), detective.token(), Map.of("expectedVersion", 3, "relationships", List.of(),
                "hypothesis", hypothesis), 400);
        hypothesis.put("facts", List.of(Map.of("relationshipId", saved.at("/relationships/0/id"), "role", "REFUTES")));
        var updated = call(post(graph), detective.token(), Map.of("expectedVersion", 3, "relationships", List.of(),
                "hypothesis", hypothesis), 200);
        assertThat(updated.at("/hypotheses/0/facts/0/role").asText()).isEqualTo("REFUTES");
        var options = Map.of("format", "TXT", "template", "SECTIONS");
        var preview = path + "/reports/preview";
        assertThat(call(post(preview), inspector.token(), options, 200).toString())
                .doesNotContain("Свидетель узнал ключ", "Владеет");
        call(get(path + "/hypotheses"), inspector.token(), null, 403);
        change(path + "/status", detective.token(), Map.of("version", 0, "status", "CLOSED"));
        assertThat(read(path + "/hypotheses", inspector.token()).at("/hypotheses/0/status").asText()).isEqualTo("ACTIVE");
        assertThat(search("Генри", inspector).path("total").asInt()).isEqualTo(3);
        assertThat(search("Генри", assistant).path("total").asInt()).isOne();
        assertThat(call(post(preview), inspector.token(), options, 200).toString())
                .contains("Ключ принадлежит Генри (На проверке)", "Свидетель узнал ключ",
                        "Опровергает — Генри (Владеет) → " + e.path("title").asText());
        call(post(graph), detective.token(), command, 409);
        change(path + "/status", inspector.token(), Map.of("version", 1, "status", "IN_PROGRESS"));
        assertThat(search("Генри", inspector).path("total").asInt()).isOne();
        call(get(path + "/hypotheses"), inspector.token(), null, 403);
    }

    @Test
    void limitsTheResultAfterFilteringAndRollsBackInvalidEdges() throws Exception {
        var detective = employee(login("admin"), "DETECTIVE");
        var id = investigation(detective);
        var other = investigation(detective);
        var path = "/api/cases/" + id + "/graph";
        db.update("""
                insert into incident_scenes (id, case_id, address, description, version)
                select nextval('dims_id'), ?, 'Лондон ' || i, 'Осмотр', 0 from generate_series(1,201) as i
                """, id);
        var graph = read(path, detective.token());
        assertThat(graph.path("total").asInt()).isEqualTo(202);
        assertThat(graph.path("nodes")).isEmpty();
        assertThat(graph.path("relationships")).isEmpty();
        assertThat(read(path + "?page=1", detective.token()).path("nodes")).isEmpty();
        assertThat(read(path + "?type=LOCATION", detective.token()).path("nodes").size()).isEqualTo(200);
        assertThat(read(path + "?type=LOCATION&page=1", detective.token()).path("nodes").size()).isOne();
        assertThat(read(path + "?q=201", detective.token()).path("nodes").size()).isOne();
        db.update("delete from incident_scenes where case_id = ? and address in ('Лондон 200', 'Лондон 201')", id);
        graph = read(path, detective.token());
        assertThat(graph.path("nodes").size()).isEqualTo(200);
        var source = graph.at("/nodes/1/ref");
        var valid = Map.of("source", source, "target", graph.at("/nodes/0/ref"), "relationshipType", "Адрес",
                "confidence", 0.75, "importance", "MEDIUM");
        var invalid = Map.of("source", source, "target", Map.of("type", "CASE", "id", other), "relationshipType", "Адрес",
                "confidence", 1, "importance", "LOW");
        call(post(path), detective.token(), Map.of("expectedVersion", 0, "relationships", List.of(valid, invalid)), 400);
        assertThat(read(path, detective.token()).get("relationships")).isEmpty();
    }
}
