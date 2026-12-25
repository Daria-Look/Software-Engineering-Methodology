package ru.casebook.dims;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.mock.web.MockMultipartFile;
import ru.casebook.dims.task.TaskService;

import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class TaskWorkflowTest extends ApiTest {
    @Autowired TaskService service;

    @Test
    void restrictsAssignmentsAndReviewsAndProtectsClosedCases() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var agent = employee(admin, "AGENT");
        var assistant = employee(admin, "ASSISTANT");
        long id = investigation(detective, agent, assistant);
        var path = "/api/cases/" + id;
        var tasks = path + "/tasks";
        call(post(path + "/evidence"), agent.token(), evidenceData(), 403);
        call(post(tasks), detective.token(), taskInput(employee(admin, "AGENT").id()), 400);
        for (String field : taskInput(agent.id()).keySet()) {
            var incomplete = taskInput(agent.id());
            incomplete.remove(field);
            call(post(tasks), detective.token(), incomplete, 400);
        }
        assertThat(read("/api/tasks", agent.token())).isEmpty();
        var invalid = taskInput(agent.id());
        invalid.put("deadline", "2020-03-01T07:00:00Z");
        call(post(tasks), detective.token(), invalid, 400);
        var task = create(tasks, assistant.token(), taskInput(agent.id()));
        assertThat(read("/api/tasks", agent.token()).size()).isOne();
        var command = tasks + "/" + task.get("id") + "/commands";
        call(post(command), detective.token(), Map.of("action", "START", "version", 0), 403);
        call(post(command), agent.token(), Map.of("action", "START", "version", 0), 200);
        var submission = Map.of("action", "SUBMIT", "text", "Показания получены", "version", 1);
        var meta = new MockMultipartFile("request", "", "application/json", json.writeValueAsBytes(submission));
        var note = new MockMultipartFile("files", "note.txt", "text/plain", "Platform 2".getBytes());
        var submitted = call(multipart(command).file(meta).file(note), agent.token(), null, 200);
        var url = tasks + "/" + task.get("id") + "/files/" + submitted.at("/files/0/id");
        assertThat(download(url, detective.token())).isEqualTo(note.getBytes());
        assertThat(download(url, agent.token())).isEqualTo(note.getBytes());
        call(post(command), agent.token(), Map.of("action", "REVIEW", "version", 2), 403);
        call(post(command), detective.token(), Map.of("action", "REVIEW", "version", 2), 200);
        call(post(command), detective.token(), Map.of("action", "REWORK", "text", "Уточните время", "version", 3), 200);
        call(post(command), agent.token(), Map.of("action", "START", "version", 4), 200);
        create(path + "/evidence", agent.token(), evidenceData());
        assertThat(read("/api/field/evidence", agent.token()).size()).isOne();
        call(put(path + "/status"), detective.token(), Map.of("status", "CLOSED", "version", 0), 409);
        change(path + "/status", detective.token(), Map.of("status", "CLOSED", "version", 0, "confirmPending", true));
        var submit = Map.of("action", "SUBMIT", "text", "В 19 часов", "version", 5);
        call(post(command), agent.token(), submit, 409);
        change(path + "/status", detective.token(), Map.of("status", "IN_PROGRESS", "version", 1));
        call(post(command), agent.token(), submit, 200);
        call(post(command), detective.token(), Map.of("action", "REVIEW", "version", 6), 200);
        var before = read(path + "/graph?type=TASK", detective.token());
        assertThat(before.get("nodes")).isEmpty();
        var accepted = call(post(command), detective.token(), Map.of("action", "ACCEPT", "version", 7), 200);
        assertThat(accepted.path("status").asText()).isEqualTo("ACCEPTED");
        var graph = read(path + "/graph?type=TASK", detective.token());
        assertThat(graph.path("version").asLong()).isEqualTo(before.path("version").asLong() + 1);
        assertThat(graph.at("/nodes/0/ref/id")).isEqualTo(task.get("id"));
        assertThat(graph.at("/nodes/0/detail").asText()).isEqualTo("В 19 часов");
        assertThat(read(path, detective.token()).path("openTasks").asLong()).isZero();
        call(post(command), detective.token(), Map.of("action", "CANCEL", "version", 8), 409);
        var preview = call(post(path + "/reports/preview"), detective.token(),
                Map.of("template", "SECTIONS", "format", "TXT"), 200);
        assertThat(preview.get("sections").toString())
                .contains("Результаты поручений", "В 19 часов").doesNotContain("Показания получены");
    }

    @Test
    void handlesLateSubmissionReassignmentExtensionCancellationAndFailure() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var first = employee(admin, "AGENT");
        var second = employee(admin, "AGENT");
        long id = investigation(detective, first, second);
        var path = "/api/cases/" + id + "/tasks";
        long task = create(path, detective.token(), taskInput(first.id())).path("id").asLong();
        String command = path + "/" + task + "/commands";
        var transfer = Map.of("action", "REASSIGN", "version", 0, "assigneeId", second.id());
        call(post(command), detective.token(), transfer, 200);
        call(post(command), detective.token(), transfer, 409);
        assertThat(read("/api/tasks", first.token()).isEmpty()).isTrue();
        call(post(command), first.token(), Map.of("action", "START", "version", 1), 404);
        call(post(command), detective.token(), Map.of("action", "EXTEND_DEADLINE", "version", 1,
                "deadline", Instant.now().plusSeconds(200000).toString()), 200);
        db.update("update tasks set deadline = current_timestamp - interval '1 minute' where id = ?", task);
        service.checkDeadlines();
        service.checkDeadlines();
        var overdue = read("/api/tasks", second.token()).get(0);
        assertThat(overdue.path("status").asText()).isEqualTo("OVERDUE");
        assertThat(overdue.path("version").asLong()).isEqualTo(3);
        call(post(command), second.token(), Map.of("action", "SUBMIT", "text", "Поздний ответ", "version", 3), 200);
        var failed = create(path, detective.token(), taskInput(first.id())).get("id");
        var failCommand = path + "/" + failed + "/commands";
        call(post(failCommand), first.token(), Map.of("action", "FAIL", "version", 0), 400);
        call(post(failCommand), first.token(), Map.of("action", "FAIL", "version", 0, "text", "Свидетель уехал"), 200);
        var cancelled = create(path, detective.token(), taskInput(first.id())).get("id");
        call(post(path + "/" + cancelled + "/commands"), detective.token(), Map.of("action", "CANCEL", "version", 0), 200);
        var preview = call(post("/api/cases/" + id + "/reports/preview"), detective.token(),
                Map.of("template", "CHRONOLOGY", "format", "HTML"), 200);
        assertThat(preview.get("sections").toString()).contains("Поздний ответ", "Не выполнено. Свидетель уехал");
    }
}
