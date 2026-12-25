package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;

class InvestigationSearchTest extends ApiTest {
    private static final String PATH = "/api/cases/search";

    @Test
    void scopesMatchesBeforeCountingAndPagingAcrossCases() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        long first = investigation(detective, assistant);
        long second = investigation(detective, assistant);
        long other = investigation(detective);
        var evidence = evidenceData();
        evidence.put("description", "Серебряная цепочка с клеймом 17%_А");
        for (long id : new long[]{first, second, other}) {
            create("/api/cases/" + id + "/evidence", detective.token(), evidence);
        }

        var found = call(get(PATH).param("q", "ЦЕПОЧКИ").param("size", "1"), assistant.token(), null, 200);
        assertThat(found.path("total").asLong()).isEqualTo(2);
        assertThat(found.at("/items/0/caseId").asLong()).isEqualTo(second);
        assertThat(found.at("/items/0/label").asText()).isEqualTo("Ключ");
        assertThat(found.at("/items/0/excerpt").asText()).contains("цепочка");
        assertThat(found.at("/items/0/related").asBoolean()).isFalse();
        assertThat(call(get(PATH).param("q", "ЦЕПОЧКИ").param("size", "1").param("page", "1"),
                assistant.token(), null, 200)
                .at("/items/0/caseId").asLong()).isEqualTo(first);
        var beyond = call(get(PATH).param("q", "ЦЕПОЧКИ").param("size", "1").param("page", "2"),
                assistant.token(), null, 200);
        assertThat(beyond.path("items")).isEmpty();
        assertThat(beyond.path("total").asLong()).isEqualTo(2);
        var none = search("Несуществующее место", assistant);
        assertThat(none.path("items")).isEmpty();
        assertThat(none.path("total").asLong()).isZero();
        assertThat(call(get(PATH).param("q", "%_"), detective.token(), null, 200).path("total").asInt())
                .isEqualTo(3);
        assertThat(call(get(PATH).param("q", "багаж"), assistant.token(), null, 200).at("/items/0/kind").asText())
                .isEqualTo("CASE");
        db.update("delete from case_members where case_id = ? and user_id = ?", second, assistant.id());
        assertThat(call(get(PATH).param("q", "цепочка"), assistant.token(), null, 200)
                .path("total").asInt()).isOne();
        call(get(PATH).param("q", "вокзал"), admin, null, 403);
        call(get(PATH).param("q", "вокзал"), employee(admin, "AGENT").token(), null, 403);
        call(get(PATH).param("q", "вокзал"), employee(admin, "LAB_ANALYST").token(), null, 403);
        call(get(PATH).param("q", " "), detective.token(), null, 400);
        call(get(PATH).param("q", "в".repeat(251)), detective.token(), null, 400);
    }

    @Test
    void findsPeoplePlacesStaffStatementsAndWorkByContent() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        var path = "/api/cases/" + investigation(detective, assistant);
        var person = create(path + "/materials/people", detective.token(), Map.of(
                "fullName", "Генри", "roleInCase", "Владелец", "alias", "Хадсон"));
        create(path + "/materials/scenes", detective.token(), Map.of(
                "address", "Бейкер-стрит", "description", "Окно во двор"));
        create(path + "/materials/interviews", detective.token(), Map.of(
                "personId", person.get("id"), "interviewedAt", "2024-02-01T10:00:00Z",
                "transcript", "Показания ".repeat(100) + "Сломанный замок"));
        create(path + "/tasks", detective.token(), taskInput(assistant.id()));

        var examples = Map.of("Хадсон", "PERSON", "Бейкер", "LOCATION", "замок", "INTERVIEW",
                detective.login(), "MEMBER", "носильщика", "TASK");
        for (var entry : examples.entrySet()) {
            var results = search(entry.getKey(), detective);
            assertThat(results.path("total").asInt()).as(entry.getKey()).isOne();
            assertThat(results.at("/items/0/kind").asText()).isEqualTo(entry.getValue());
            if (entry.getValue().equals("INTERVIEW")) {
                assertThat(results.at("/items/0/excerpt").asText()).contains("замок").hasSizeLessThanOrEqualTo(200);
            }
        }
    }
}
