package ru.casebook.dims;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@PostgresTest
@Import(ApiTest.Isolation.class)
abstract class ApiTest {
    private static final String SCHEMA = "casebook_test_" + UUID.randomUUID().toString().replace("-", "");
    static final String PASSWORD = UUID.randomUUID().toString();
    static Path storage;

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry properties) throws IOException {
        var url = System.getenv("DIMS_TEST_DATABASE_URL");
        storage = Files.createTempDirectory(SCHEMA);
        properties.add("spring.datasource.url", () -> url + (url.contains("?") ? "&" : "?") + "currentSchema=" + SCHEMA);
        properties.add("spring.flyway.default-schema", () -> SCHEMA);
        properties.add("dims.admin-password", () -> PASSWORD);
        properties.add("dims.substances-url", () -> "");
        properties.add("dims.storage-path", storage::toString);
        properties.add("dims.deadline-interval", () -> "1h");
    }

    @TestConfiguration
    static class Isolation {
        @Bean
        DisposableBean cleanup(JdbcTemplate jdbc) {
            return () -> {
                jdbc.execute("drop schema " + SCHEMA + " cascade");
                try (var paths = Files.walk(storage)) {
                    for (var path : paths.sorted(Comparator.reverseOrder()).toList()) Files.delete(path);
                }
            };
        }
    }

    JsonNode call(MockHttpServletRequestBuilder request, String token, Object body, int expected) throws Exception {
        if (token != null) request.header(HttpHeaders.AUTHORIZATION, "Bearer " + token);
        if (body != null) request.contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsBytes(body));
        var response = mvc.perform(request).andReturn().getResponse();
        if (response.getStatus() != expected) {
            throw new AssertionError("Expected HTTP " + expected + ", got " + response.getStatus()
                    + ": " + response.getContentAsString(java.nio.charset.StandardCharsets.UTF_8));
        }
        return json.readTree(response.getContentAsByteArray());
    }

    String login(String login) throws Exception {
        return call(post("/api/auth/login"), null, Map.of("login", login, "password", PASSWORD), 200)
                .get("token").asText();
    }

    JsonNode search(String term, Staff user) throws Exception {
        return call(get("/api/cases/search").param("q", term), user.token(), null, 200);
    }

    JsonNode read(String path, String token) throws Exception {
        return call(get(path), token, null, 200);
    }

    JsonNode create(String path, String token, Object body) throws Exception {
        return call(post(path), token, body, 201);
    }

    JsonNode change(String path, String token, Object body) throws Exception {
        return call(put(path), token, body, 200);
    }

    byte[] download(String path, String token) throws Exception {
        return mvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
    }

    record Staff(long id, String token, String login) {}

    Map<String, Object> labInput(long evidenceId) {
        return new java.util.HashMap<>(Map.of("evidenceId", evidenceId, "analysisType", "Состав металла",
                "questions", "Из чего сделан ключ?", "deadline", java.time.Instant.now().plusSeconds(86400).toString()));
    }

    Map<String, Object> taskInput(long assignee) {
        return new java.util.HashMap<>(Map.of("title", "Опросить носильщика", "description", "Сверить показания",
                "assigneeId", assignee, "priority", "HIGH",
                "deadline", java.time.Instant.now().plusSeconds(86400).toString()));
    }

    Map<String, Object> evidenceData() {
        return new java.util.HashMap<>(Map.of(
                "title", "Ключ", "description", "Ключ от чемодана", "location", "Вокзал",
                "importance", "HIGH", "type", "MATERIAL", "foundAt", "2024-02-01T10:00:00Z",
                "coordinates", Map.of("latitude", 51.5, "longitude", -0.14)));
    }

    Staff employee(String admin, String role) throws Exception {
        var login = "user-" + UUID.randomUUID();
        var response = create("/api/admin/users", admin, Map.of(
                "login", login, "fullName", "Сотрудник " + login, "password", PASSWORD,
                "role", role, "caseIds", List.of()));
        return new Staff(response.at("/user/id").asLong(), login(login), login);
    }

    long investigation(Staff owner, Staff... participants) throws Exception {
        return create("/api/cases", owner.token(), Map.of("title", "Кража на вокзале", "description", "Пропал багаж",
                "openedAt", "2024-02-01", "priority", "HIGH", "responsibleUserId", owner.id(),
                "memberIds", java.util.Arrays.stream(participants).map(Staff::id).toList())).at("/summary/id").asLong();
    }
}
