package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class CaseAccessTest extends ApiTest {
    @Test
    void requiresTheWholeCaseCardAndAssignsTheInitialStatusOnTheServer() throws Exception {
        var admin = login("admin");
        var inspector = employee(admin, "INSPECTOR");
        var detective = employee(admin, "DETECTIVE");
        var values = Map.<String, Object>of("title", "Кража на вокзале", "description", "Пропал багаж",
                "openedAt", "2024-02-01", "priority", "HIGH", "responsibleUserId", detective.id());
        for (String field : values.keySet()) {
            var input = new java.util.HashMap<>(values);
            input.remove(field);
            call(post("/api/cases"), inspector.token(), input, 400);
        }
        var closed = new java.util.HashMap<>(values);
        closed.put("status", "CLOSED");
        call(post("/api/cases"), inspector.token(), closed, 400);
        assertThat(read("/api/cases", inspector.token()).at("/cases/total").asLong()).isZero();
        var first = create("/api/cases", inspector.token(), values);
        var second = create("/api/cases", detective.token(), values);
        assertThat(first.at("/summary/status").asText()).isEqualTo("NEW");
        assertThat(first.at("/summary/responsible/id").asLong()).isEqualTo(detective.id());
        assertThat(first.at("/summary/number").asText()).isNotBlank().isNotEqualTo(second.at("/summary/number").asText());
    }

    @Test
    void enforcesGrantsOnSearchAndDirectLinksAndRetainsBlockedAccounts() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        var id = investigation(detective);
        var path = "/api/cases/" + id;
        var user = "/api/admin/users/" + assistant.id();
        call(get("/api/admin/audit"), detective.token(), null, 403);
        call(get("/api/admin/users"), assistant.token(), null, 403);
        call(get(path), assistant.token(), null, 404);
        assertThat(read("/api/cases", assistant.token()).at("/cases/total").asLong()).isZero();
        assertThat(read("/api/cases/owners", assistant.token())).isEmpty();
        var grant = change(user + "/access", admin, Map.of("role", "ASSISTANT", "caseIds", List.of(id), "version", 0));
        assertThat(grant.at("/user/version").asLong()).isOne();
        assertThat(read("/api/cases/owners", assistant.token()).at("/0/id").asLong()).isEqualTo(detective.id());
        assertThat(read("/api/cases?q=багажа&priority=HIGH&status=NEW", assistant.token())
                .at("/cases/items/0/id").asLong()).isEqualTo(id);
        assertThat(read(path, assistant.token()).at("/summary/status").asText()).isEqualTo("NEW");
        assertThat(read("/api/notifications", assistant.token()).path("unread").asLong()).isOne();
        call(put("/api/notifications/read"), assistant.token(), null, 204);
        assertThat(read("/api/notifications", assistant.token()).path("unread").asLong()).isZero();
        var revoke = Map.of("role", "ASSISTANT", "caseIds", List.of(), "version", 1);
        change(user + "/access", admin, revoke);
        call(get(path), assistant.token(), null, 404);
        call(put(user + "/access"), admin, revoke, 409);
        call(delete(user + "?version=2"), admin, null, 204);
        call(get("/api/auth/me"), assistant.token(), null, 401);
        call(post("/api/auth/login"), null, Map.of("login", assistant.login(), "password", PASSWORD), 401);
        assertThat(read(user, admin).at("/user/status").asText()).isEqualTo("BLOCKED");
        assertThat(read("/api/admin/users?status=BLOCKED&q=" + assistant.login(), admin).path("total").asLong()).isOne();
        var history = read("/api/admin/audit?actorId=" + assistant.id() + "&size=1", admin);
        assertThat(history.at("/items/0/actorName").asText()).isEqualTo("Сотрудник " + assistant.login());
        assertThat(history.at("/items/0/actorId").asLong()).isEqualTo(assistant.id());
        assertThat(history.toString()).doesNotContain("passwordHash");
    }

    @Test
    void removesCaseNotificationsFromTheInboxWhenAccessIsRevoked() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        var id = investigation(detective, assistant);
        var before = read("/api/notifications", assistant.token());
        assertThat(before.at("/notifications/items/0/caseId").asLong()).isEqualTo(id);
        assertThat(before.path("unread").asLong()).isOne();

        change("/api/admin/users/" + assistant.id() + "/access", admin,
                Map.of("role", "ASSISTANT", "caseIds", List.of(), "version", 0));
        var after = read("/api/notifications", assistant.token());
        assertThat(after.path("accountVersion").asLong()).isOne();
        assertThat(after.path("unread").asLong()).isOne();
        assertThat(after.at("/notifications/total").asLong()).isOne();
        assertThat(after.at("/notifications/items/0/type").asText()).isEqualTo("ACCESS_CHANGED");
        call(put("/api/notifications/read"), assistant.token(), null, 204);
        assertThat(read("/api/notifications", assistant.token()).path("unread").asLong()).isZero();
    }

    @Test
    void showsTheAgentOnlyTheAssignedCaseBriefAndPersonalTasks() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var agent = employee(admin, "AGENT");
        var other = employee(admin, "AGENT");
        var id = investigation(detective, agent, other);
        var path = "/api/cases/" + id;
        var restricted = "/api/cases/" + investigation(detective);
        var brief = read(path, agent.token());
        assertThat(brief.fieldNames()).toIterable().containsExactlyInAnyOrder(
                "id", "number", "title", "status", "priority", "openedAt", "description");
        assertThat(brief.get("description").asText()).isEqualTo("Пропал багаж");
        assertThat(brief.get("id").asLong()).isEqualTo(id);
        var mine = create(path + "/tasks", detective.token(), taskInput(agent.id()));
        create(path + "/tasks", detective.token(), taskInput(other.id()));
        var tasks = read("/api/tasks?caseId=" + id, agent.token());
        assertThat(tasks.size()).isOne();
        assertThat(tasks.at("/0/id")).isEqualTo(mine.get("id"));
        call(get(restricted), agent.token(), null, 404);
        call(get(restricted), null, null, 401);
        call(get("/api/cases"), agent.token(), null, 403);
        call(put(path + "/status"), agent.token(), Map.of("status", "CLOSED", "version", 0), 403);
        call(put("/api/admin/users/" + agent.id() + "/access"), agent.token(),
                Map.of("role", "DETECTIVE", "caseIds", List.of(id), "version", 0), 403);
        assertThat(read(path, agent.token())).isEqualTo(brief);
    }

    @Test
    void onlyTheResponsibleDetectiveCanAddMembersDuringAnEdit() throws Exception {
        var admin = login("admin");
        var owner = employee(admin, "DETECTIVE");
        var inspector = employee(admin, "INSPECTOR");
        var assistant = employee(admin, "ASSISTANT");
        var id = investigation(owner, inspector);
        var path = "/api/cases/" + id;
        var input = Map.of("title", "Дело о письме", "description", "Свидетель передал письмо",
                "priority", "HIGH", "openedAt", "2024-02-01", "responsibleUserId", owner.id(),
                "memberIds", List.of(assistant.id()), "version", 0);
        assertThat(read("/api/cases/staff", owner.token()).toString()).contains(assistant.login());
        call(put(path), inspector.token(), input, 403);
        var invalid = new HashMap<String, Object>(input);
        invalid.put("memberIds", List.of(assistant.id(), Long.MAX_VALUE));
        call(put(path), owner.token(), invalid, 400);
        call(get(path), assistant.token(), null, 404);
        var updated = change(path, owner.token(), input);
        assertThat(updated.get("version").asInt()).isEqualTo(1);
        assertThat(read(path, assistant.token()).get("description").asText()).isEqualTo("Свидетель передал письмо");
        assertThat(read("/api/admin/cases", admin).toString()).contains("Дело о письме");
        call(put(path), owner.token(), input, 409);
        assertThat(read("/api/notifications", assistant.token()).path("unread").asLong()).isOne();
    }

    @Test
    void enforcesTransitionsAndOptimisticVersion() throws Exception {
        var admin = login("admin");
        var inspector = employee(admin, "INSPECTOR");
        var id = investigation(inspector);
        var path = "/api/cases/" + id;
        var close = Map.of("status", "CLOSED", "version", 0);
        call(put(path + "/status"), inspector.token(), Map.of("status", "NEW", "version", 0), 409);
        var closed = change(path + "/status", inspector.token(), close);
        assertThat(closed.get("closedBy").asLong()).isEqualTo(inspector.id());
        assertThat(closed.get("closedAt").isNull()).isFalse();
        call(put(path + "/status"), inspector.token(), close, 409);
        var reopened = change(path + "/status", inspector.token(), Map.of("status", "IN_PROGRESS", "version", 1));
        assertThat(reopened.get("closedAt").isNull()).isTrue();
        assertThat(reopened.at("/summary/status").asText()).isEqualTo("IN_PROGRESS");
    }
}
