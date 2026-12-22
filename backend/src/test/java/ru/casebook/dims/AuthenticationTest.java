package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class AuthenticationTest extends ApiTest {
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
