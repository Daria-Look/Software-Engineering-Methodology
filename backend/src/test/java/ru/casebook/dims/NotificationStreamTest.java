package ru.casebook.dims;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MvcResult;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class NotificationStreamTest extends ApiTest {
    @Test
    void refreshesTheRecipientAndClosesOnlyTheRevokedSessions() throws Exception {
        var admin = login("admin");
        var assistant = employee(admin, "ASSISTANT");
        var inspector = employee(admin, "INSPECTOR");
        var secondToken = login(assistant.login());
        var first = subscribe(assistant.token());
        var second = subscribe(secondToken);
        var other = subscribe(inspector.token());

        call(put("/api/notifications/read"), assistant.token(), null, 204);
        assertThat(events(first)).containsExactly("event:refresh", "event:refresh");
        assertThat(events(second)).isEqualTo(events(first));
        assertThat(events(other)).containsExactly("event:refresh");

        call(post("/api/auth/logout"), assistant.token(), null, 204);
        mvc.perform(asyncDispatch(first)).andExpect(status().isOk());
        assertThat(events(first)).endsWith("event:logout");
        assertThat(events(second)).doesNotContain("event:logout");
        change("/api/admin/users/" + assistant.id() + "/access", admin,
                Map.of("role", "AGENT", "caseIds", List.of(), "version", 0));
        mvc.perform(asyncDispatch(second)).andExpect(status().isOk());
        assertThat(events(second)).endsWith("event:logout");
        assertThat(events(other)).containsExactly("event:refresh");

        call(post("/api/auth/logout"), inspector.token(), null, 204);
        mvc.perform(asyncDispatch(other)).andExpect(status().isOk());
        assertThat(events(other)).containsExactly("event:refresh", "event:logout");
    }

    private MvcResult subscribe(String token) throws Exception {
        return mvc.perform(get("/api/notifications/stream").header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(request().asyncStarted()).andReturn();
    }

    private List<String> events(MvcResult result) throws Exception {
        return result.getResponse().getContentAsString().lines()
                .filter(line -> line.startsWith("event:") && !line.equals("event:heartbeat")).toList();
    }
}
