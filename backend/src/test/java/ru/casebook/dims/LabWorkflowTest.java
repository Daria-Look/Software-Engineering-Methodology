package ru.casebook.dims;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import ru.casebook.dims.task.TaskService;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class LabWorkflowTest extends ApiTest {
    @Test
    void releasesUnfinishedWorkWhenTheAnalystIsBlockedAndKeepsTheOriginalAuthor() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var first = employee(admin, "LAB_ANALYST");
        var second = employee(admin, "LAB_ANALYST");
        long id = investigation(detective, first, second);
        var base = "/api/cases/" + id;
        var path = base + "/labs/";
        var completed = create(base + "/evidence", detective.token(), evidenceData());
        var previous = create(base + "/labs", detective.token(), labInput(completed.path("id").asLong()));
        var done = path + previous.get("id");
        change(done + "/accept", first.token(), Map.of("version", 0));
        create(done + "/result", first.token(), Map.of("version", 1, "conclusion", "Латунь"));

        var pending = create(base + "/evidence", detective.token(), evidenceData());
        var request = create(base + "/labs", detective.token(), labInput(pending.path("id").asLong()));
        var current = path + request.get("id");
        change(current + "/accept", first.token(), Map.of("version", 0));
        assertThat(read("/api/labs", second.token())).isEmpty();

        call(delete("/api/admin/users/" + first.id() + "?version=0"), admin, null, 204);
        call(get("/api/labs"), first.token(), null, 401);
        var queue = read("/api/labs", second.token());
        assertThat(queue).hasSize(1);
        assertThat(queue.at("/0/id")).isEqualTo(request.get("id"));
        assertThat(queue.at("/0/taskId")).isEqualTo(request.get("taskId"));
        assertThat(queue.at("/0/status").asText()).isEqualTo("CREATED");
        assertThat(queue.at("/0/taskStatus").asText()).isEqualTo("ASSIGNED");
        assertThat(queue.at("/0/analystId").isNull()).isTrue();
        assertThat(read("/api/notifications", second.token()).toString()).containsOnlyOnce("LAB_REQUEUED");
        call(put(current + "/accept"), second.token(), Map.of("version", 1), 409);
        var accepted = change(current + "/accept", second.token(), Map.of("version", queue.at("/0/version")));
        var result = create(current + "/result", second.token(),
                Map.of("version", accepted.get("version"), "conclusion", "Медь"));
        assertThat(result.at("/result/analystId").asLong()).isEqualTo(second.id());
        var reports = read("/api/labs?caseId=" + id, detective.token());
        assertThat(reports).hasSize(2);
        assertThat(reports.at("/0/result/analystId").asLong()).isEqualTo(first.id());
        assertThat(reports.at("/0/result/conclusion").asText()).isEqualTo("Латунь");
    }

    @Test
    void lossOfOneGrantReleasesOnlyThatAssignmentAndRoleChangeRespectsClosedCases() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var first = employee(admin, "LAB_ANALYST");
        var second = employee(admin, "LAB_ANALYST");
        long left = investigation(detective, first, second);
        long right = investigation(detective, first, second);
        for (long id : new long[]{left, right}) {
            var base = "/api/cases/" + id;
            var evidence = create(base + "/evidence", detective.token(), evidenceData());
            var input = labInput(evidence.path("id").asLong());
            input.put("analystId", first.id());
            create(base + "/labs", detective.token(), input);
        }
        var user = "/api/admin/users/" + first.id() + "/access";
        var queue = "/api/labs?caseId=";
        change(user, admin, Map.of("role", "LAB_ANALYST", "caseIds", List.of(right), "version", 0));
        assertThat(read(queue + left, second.token())).hasSize(1);
        assertThat(read(queue + right, second.token())).isEmpty();
        var status = "/api/cases/" + right + "/status";
        change(status, detective.token(), Map.of("status", "CLOSED", "version", 0, "confirmPending", true));
        change(user, admin, Map.of("role", "ASSISTANT", "caseIds", List.of(right), "version", 1));
        assertThat(read(queue + right, detective.token()).at("/0/analystId").asLong()).isEqualTo(first.id());
        assertThat(read(queue + right, second.token())).isEmpty();
        change(status, detective.token(), Map.of("status", "IN_PROGRESS", "version", 1));
        assertThat(read(queue + right, second.token())).hasSize(1);
        assertThat(read(queue + right, second.token()).at("/0/analystId").isNull()).isTrue();
    }

    @Test
    void separatesTheDetectivesAssessmentFromTheAnalystsConclusionAndInvalidatesOldPreviews() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var inspector = employee(admin, "INSPECTOR");
        var analyst = employee(admin, "LAB_ANALYST");
        var assistant = employee(admin, "ASSISTANT");
        long id = investigation(detective, inspector, analyst, assistant);
        var base = "/api/cases/" + id;
        var evidence = create(base + "/evidence", detective.token(), evidenceData());
        var request = create(base + "/labs", detective.token(), labInput(evidence.path("id").asLong()));
        var path = base + "/labs/" + request.get("id");
        var assessment = path + "/assessment";
        call(put(assessment), detective.token(), Map.of("version", 0, "text", "Пока нет результата"), 409);
        change(path + "/accept", analyst.token(), Map.of("version", 0));
        create(path + "/result", analyst.token(), Map.of("version", 1, "conclusion", "В составе есть гипс"));
        var options = Map.of("format", "TXT", "template", "CHRONOLOGY");
        var preview = call(post(base + "/reports/preview"), detective.token(), options, 200);
        var text = "Мел.".repeat(2500);
        var input = Map.of("version", 2, "text", text);
        for (var user : new Staff[]{assistant, inspector, analyst}) call(put(assessment), user.token(), input, 403);
        call(put(assessment), detective.token(), Map.of("version", 2, "text", " "), 400);
        call(put(assessment), detective.token(), Map.of("version", 2, "text", "Я".repeat(100001)), 400);
        var updated = change(assessment, detective.token(), input);
        assertThat(updated.at("/assessment/text").asText()).hasSize(10000).isEqualTo(text);
        assertThat(updated.at("/assessment/authorId").asLong()).isEqualTo(detective.id());
        assertThat(updated.at("/result/conclusion").asText()).isEqualTo("В составе есть гипс");
        call(put(assessment), detective.token(), input, 409);
        call(post(base + "/reports"), detective.token(),
                Map.of("options", options, "fingerprint", preview.get("fingerprint")), 409);

        var revised = "Образец взят в мастерской";
        change(assessment, detective.token(), Map.of("version", 3, "text", revised));
        var labs = "/api/labs?caseId=" + id;
        assertThat(read(labs, inspector.token()).at("/0/assessment/text").asText()).isEqualTo(revised);
        assertThat(search("мастерской", inspector).at("/items/0/kind").asText()).isEqualTo("LAB");
        assertThat(search("мастерской", assistant).path("total").asInt()).isZero();
        assertThat(search("гипс", assistant)
                .at("/items/0/excerpt").asText()).contains("гипс").doesNotContain(revised);
        for (var user : new Staff[]{assistant, analyst}) {
            assertThat(read(labs, user.token()).toString()).contains("В составе есть гипс").doesNotContain(revised);
        }
        var report = call(post(base + "/reports/preview"), inspector.token(), options, 200);
        assertThat(report.path("sections").toString()).contains("В составе есть гипс", revised, detective.login(), analyst.login());
        change(base + "/status", detective.token(), Map.of("status", "CLOSED", "version", 0));
        call(put(assessment), detective.token(), Map.of("version", 4, "text", "Новая запись"), 409);
    }

    @Test
    void notifiesTheLabQueueOnceAndAcceptsALateTextConclusion(@Autowired TaskService tasks) throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var first = employee(admin, "LAB_ANALYST");
        var second = employee(admin, "LAB_ANALYST");
        var base = "/api/cases/" + investigation(detective, first, second);
        change(base + "/status", detective.token(), Map.of("status", "IN_PROGRESS", "version", 0));
        var evidence = create(base + "/evidence", detective.token(), evidenceData());
        var request = create(base + "/labs", detective.token(), labInput(evidence.path("id").asLong()));
        var path = base + "/labs/" + request.get("id");
        db.update("update tasks set deadline = current_timestamp - interval '1 minute' where id = ?",
                request.get("taskId").asLong());
        tasks.checkDeadlines();
        tasks.checkDeadlines();
        for (var user : new Staff[]{detective, first, second}) {
            var events = read("/api/notifications", user.token()).at("/notifications/items");
            assertThat(events.toString()).containsOnlyOnce("TASK_OVERDUE");
        }
        var started = change(path + "/accept", second.token(), Map.of("version", 0));
        assertThat(started.path("taskStatus").asText()).isEqualTo("OVERDUE");
        var response = create(path + "/result", second.token(),
                Map.of("version", started.get("version"), "conclusion", "Латунь со следами никеля"));
        assertThat(response.path("taskStatus").asText()).isEqualTo("COMPLETED");
        assertThat(response.at("/result/files")).isEmpty();
        var preview = call(post(base + "/reports/preview"), detective.token(),
                Map.of("format", "TXT", "template", "SECTIONS"), 200);
        assertThat(preview.get("sections").toString())
                .contains("в работе", "Латунь со следами никеля", "51.5", "-0.14")
                .doesNotContain("Данные ожидаются");
        assertThat(preview.get("openLabs")).isEmpty();
    }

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
        var past = new HashMap<>(input);
        past.put("deadline", "2020-01-01T10:00:00Z");
        call(post(path + "/labs"), detective.token(), past, 400);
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
        var text = "Латунь. ".repeat(12499) + "Образец.";
        assertThat(text).hasSize(100000);
        call(post(target + "/result"), analyst.token(), Map.of("version", 1, "conclusion", text + "Я"), 400);
        var conclusion = Map.of("version", 1, "conclusion", text, "resultText", "М".repeat(15000));
        call(post(target + "/result"), detective.token(), conclusion, 403);
        var meta = new MockMultipartFile("request", "", "application/json", json.writeValueAsBytes(conclusion));
        var file = new MockMultipartFile("files", "test.txt", "text/plain", "Result".getBytes());
        var result = call(multipart(target + "/result").file(meta).file(file), analyst.token(), null, 201);
        assertThat(result.get("status").asText()).isEqualTo("COMPLETED");
        assertThat(result.get("taskStatus").asText()).isEqualTo("COMPLETED");
        assertThat(result.at("/result/conclusion").asText()).isEqualTo(text);
        assertThat(result.at("/result/resultText").asText()).hasSize(15000);
        assertThat(result.at("/result/files").size()).isOne();
        var url = target + "/files/" + result.at("/result/files/0/id");
        assertThat(download(url, detective.token())).isEqualTo(file.getBytes());
        call(get(url), other.token(), null, 404);
        call(get(url + "?evidence=true"), analyst.token(), null, 404);
        var graph = read(path + "/graph?type=LAB", detective.token());
        assertThat(graph.at("/nodes/0/ref/id")).isEqualTo(request.get("id"));
        assertThat(graph.at("/nodes/0/detail").asText()).isEqualTo(text);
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
        Callable<Integer> create = () -> mvc.perform(post(path + "/labs")
                        .header("Authorization", "Bearer " + detective.token())
                        .contentType("application/json").content(json.writeValueAsBytes(input)))
                .andReturn().getResponse().getStatus();
        assertThat(race(create, create)).containsExactlyInAnyOrder(201, 409);

        var queue = read("/api/labs", analyst.token());
        assertThat(queue).hasSize(1);
        var url = path + "/labs/" + queue.at("/0/id") + "/accept";
        var statuses = race(() -> claim(url, analyst), () -> claim(url, second));
        assertThat(statuses).containsExactlyInAnyOrder(200, 404);
        var owner = statuses.get(0) == 200 ? analyst : second;
        var other = statuses.get(0) == 200 ? second : analyst;
        assertThat(read("/api/labs", other.token())).isEmpty();
        assertThat(read("/api/labs", owner.token()).at("/0/analystId").asLong()).isEqualTo(owner.id());
    }

    private int claim(String path, Staff analyst) throws Exception {
        return mvc.perform(put(path).header("Authorization", "Bearer " + analyst.token())
                        .contentType("application/json").content(json.writeValueAsBytes(Map.of("version", 0))))
                .andReturn().getResponse().getStatus();
    }

    private List<Integer> race(Callable<Integer> one, Callable<Integer> two) throws Exception {
        var pool = Executors.newFixedThreadPool(2);
        var start = new CyclicBarrier(2);
        try {
            var first = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return one.call();
            });
            var second = pool.submit(() -> {
                start.await(10, TimeUnit.SECONDS);
                return two.call();
            });
            return List.of(first.get(60, TimeUnit.SECONDS), second.get(60, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }
    }
}
