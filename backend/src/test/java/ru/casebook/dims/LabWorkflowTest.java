package ru.casebook.dims;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;

import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class LabWorkflowTest extends ApiTest {
    @Test
    void createsOneTaskPerEvidenceAndRestrictsConclusionToTheAssignee() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        var analyst = employee(admin, "LAB_ANALYST");
        var other = employee(admin, "LAB_ANALYST");
        assertThat(read("/api/labs/substances", analyst.token())).isEmpty();
        call(get("/api/labs/substances"), detective.token(), null, 403);
        long id = investigation(detective, assistant, analyst, other);
        var path = "/api/cases/" + id;
        var evidence = create(path + "/evidence", assistant.token(), evidenceData());
        var input = labInput(evidence.path("id").asLong());
        input.put("analystId", analyst.id());
        var request = create(path + "/labs", assistant.token(), input);
        var target = path + "/labs/" + request.get("id");
        var duplicate = call(post(path + "/labs"), detective.token(), input, 409);
        assertThat(duplicate.at("/details/requestId")).isEqualTo(request.get("id"));
        assertThat(read(path + "/evidence", detective.token()).at("/0/status").asText()).isEqualTo("UNDER_EXAMINATION");
        assertThat(read("/api/labs", other.token()).isEmpty()).isTrue();
        assertThat(read("/api/tasks?caseId=" + id, detective.token()).isEmpty()).isTrue();
        call(put(target + "/accept"), other.token(), Map.of("version", 0), 404);
        change(target + "/accept", analyst.token(), Map.of("version", 0));
        call(put(target + "/accept"), analyst.token(), Map.of("version", 0), 409);
        assertThat(read(path + "/graph?type=LAB", detective.token()).get("nodes")).isEmpty();
        var text = "Латунь. ".repeat(12500);
        assertThat(text).hasSize(100000);
        call(post(target + "/result"), analyst.token(), Map.of("version", 1, "conclusion", text + "Я"), 400);
        var conclusion = Map.of("version", 1, "conclusion", text, "resultText", "М".repeat(15000));
        call(post(target + "/result"), detective.token(), conclusion, 403);
        var meta = new MockMultipartFile("request", "", "application/json", json.writeValueAsBytes(conclusion));
        var file = new MockMultipartFile("files", "test.txt", "text/plain", "Result".getBytes());
        var result = call(multipart(target + "/result").file(meta).file(file), analyst.token(), null, 201);
        assertThat(result.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(result.get("taskStatus").asText()).isEqualTo("COMPLETED");
        assertThat(result.at("/result/conclusion").asText()).isEqualTo(text.strip());
        assertThat(result.at("/result/resultText").asText()).hasSize(15000);
        assertThat(result.at("/result/files").size()).isOne();
        var graph = read(path + "/graph?type=LAB", detective.token());
        assertThat(graph.at("/nodes/0/ref/id")).isEqualTo(request.get("id"));
        assertThat(graph.at("/nodes/0/detail").asText()).isEqualTo(text.strip());
        call(post(target + "/result"), analyst.token(), conclusion, 409);
        assertThat(read(path + "/evidence", detective.token()).at("/0/status").asText()).isEqualTo("EXAMINED");
        assertThat(read("/api/notifications", assistant.token()).toString()).contains("LAB_COMPLETED");
        assertThat(read(path, detective.token()).get("openLabs").asLong()).isZero();
        create(path + "/labs", detective.token(), input);
    }

    @Test
    void serializesConcurrentRequestsAndAllowsOnlyOneAnalystToClaimTheQueue() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var analyst = employee(admin, "LAB_ANALYST");
        var second = employee(admin, "LAB_ANALYST");
        long id = investigation(detective, analyst, second);
        var path = "/api/cases/" + id;
        var evidence = create(path + "/evidence", detective.token(), evidenceData());
        var input = labInput(evidence.path("id").asLong());
        var pool = Executors.newFixedThreadPool(2);
        var start = new CountDownLatch(1);
        try {
            java.util.concurrent.Callable<Integer> create = () -> {
                start.await();
                var request = post(path + "/labs").header("Authorization", "Bearer " + detective.token())
                        .contentType("application/json").content(json.writeValueAsBytes(input));
                return mvc.perform(request).andReturn().getResponse().getStatus();
            };
            var first = pool.submit(create);
            var next = pool.submit(create);
            start.countDown();
            assertThat(java.util.List.of(first.get(), next.get())).containsExactlyInAnyOrder(201, 409);
        } finally {
            pool.shutdownNow();
        }
        var queue = read("/api/labs", analyst.token());
        assertThat(queue.size()).isOne();
        var claim = path + "/labs/" + queue.at("/0/id") + "/accept";
        change(claim, analyst.token(), Map.of("version", 0));
        call(put(claim), second.token(), Map.of("version", 0), 404);
        assertThat(read("/api/labs", second.token()).size()).isZero();
    }
}
