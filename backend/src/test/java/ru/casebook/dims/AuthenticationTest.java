package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class AuthenticationTest extends ApiTest {
    @Test
    void rejectsDuplicateLoginStaleProfileAndRoleChanges() throws Exception {
        var assistant = employee(login("admin"), "ASSISTANT");
        var path = "/api/auth/me";
        var profile = new HashMap<String, Object>(Map.of(
                "fullName", "Генри Бейкер", "login", "admin", "officeAddress", "Лондон", "version", 0));
        call(put(path), assistant.token(), profile, 409);
        profile.put("login", assistant.login());
        profile.put("role", "ADMIN");
        call(put(path), assistant.token(), profile, 400);
        profile.remove("role");
        var updated = change(path, assistant.token(), profile);
        assertThat(updated.get("version").asInt()).isEqualTo(1);
        assertThat(updated.get("role").asText()).isEqualTo("ASSISTANT");
        call(put(path), assistant.token(), profile, 409);
        assertThat(read(path, assistant.token()).get("officeAddress").asText()).isEqualTo("Лондон");
    }

    @Test
    void restrictsScriptsToTheApplicationAndRejectsFraming() throws Exception {
        var response = mvc.perform(get("/api/auth/me")).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getHeader("Content-Security-Policy"))
                .contains("default-src 'self'", "script-src 'self';", "object-src 'none'", "frame-ancestors 'none'");
        assertThat(response.getHeader("X-Content-Type-Options")).isEqualTo("nosniff");
    }

    @Test
    void requiresLiveSessionAndAuditsLogout() throws Exception {
        call(get("/api/auth/me").header("X-User-Id", "1000"), null, null, 401);
        call(post("/api/auth/login"), null, Map.of("login", "admin", "password", "incorrect"), 401);
        var token = login("Admin");
        var profile = read("/api/auth/me", token);
        assertThat(profile.get("role").asText()).isEqualTo("ADMIN");
        assertThat(profile.has("passwordHash")).isFalse();
        assertThat(db.queryForObject("select password_hash from users where login = 'admin'", String.class))
                .startsWith("$2").doesNotContain(PASSWORD);
        call(post("/api/auth/logout"), token, null, 204);
        call(get("/api/auth/me"), token, null, 401);
        assertThat(read("/api/admin/audit", login("admin")).path("items").toString()).contains("LOGOUT");
    }
}
