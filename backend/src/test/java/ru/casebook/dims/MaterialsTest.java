package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class MaterialsTest extends ApiTest {
    @Test
    void keepsWitnessesAndRecordedEventsWithinTheirCase() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        long id = investigation(detective, assistant);
        var path = "/api/cases/" + id + "/materials";
        var person = create(path + "/people", assistant.token(), Map.of(
                "fullName", "Генри Бейкер", "roleInCase", "Свидетель", "alias", "Г. Б."));
        var scene = create(path + "/scenes", detective.token(), Map.of(
                "address", "Лондон, Тоттенхэм-Корт-роуд", "description", "Место находки",
                "coordinates", Map.of("latitude", 51.5, "longitude", -0.13)));
        var statement = Map.of("personId", person.get("id"), "interviewedAt", "2024-02-02T18:00:00Z",
                "transcript", "Потерял шляпу на перекрёстке.", "credibility", 0.8);
        create(path + "/interviews", assistant.token(), statement);
        var other = "/api/cases/" + investigation(detective) + "/materials";
        call(post(other + "/interviews"), detective.token(), statement, 404);
        var materials = read(path, detective.token());
        assertThat(materials.at("/people/0/fullName").asText()).isEqualTo("Генри Бейкер");
        assertThat(materials.at("/scenes/0/id")).isEqualTo(scene.get("id"));
        assertThat(materials.at("/interviews/0/personId")).isEqualTo(person.get("id"));
        var revision = Map.of("fullName", "Генри Бейкер", "roleInCase", "Потерпевший", "alias", "Г. Б.", "version", 0);
        change(path + "/people/" + person.get("id"), detective.token(), revision);
        call(put(path + "/people/" + person.get("id")), detective.token(), revision, 409);
        assertThat(read(path, assistant.token()).at("/people/0/roleInCase").asText()).isEqualTo("Потерпевший");
    }
}
