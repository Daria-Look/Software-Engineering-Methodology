package ru.casebook.dims;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.MessageDigest;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class ReportTest extends ApiTest {
    @Test
    void requiresFreshPreviewAndPendingConfirmationAndVerifiesImmutableDownload() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var analyst = employee(admin, "LAB_ANALYST");
        var inspector = employee(admin, "INSPECTOR");
        long id = investigation(detective, analyst, inspector);
        var path = "/api/cases/" + id;
        var reports = path + "/reports";
        var options = Map.of("format", "HTML", "template", "SECTIONS");
        var first = call(post(reports + "/preview"), detective.token(), options, 200);
        var data = evidenceData();
        data.put("title", "Ключ <b>номер 8</b>");
        long evidence = create(path + "/evidence", detective.token(), data).get("id").asLong();
        create(path + "/labs", detective.token(), labInput(evidence));
        var old = Map.of("options", options, "fingerprint", first.get("fingerprint"));
        call(post(reports), detective.token(), old, 409);
        var preview = call(post(reports + "/preview"), detective.token(), options, 200);
        assertThat(preview.get("openLabs").size()).isOne();
        call(post(reports), detective.token(), Map.of("options", options, "fingerprint", preview.get("fingerprint")), 409);
        var report = create(reports, detective.token(), Map.of("options", options,
                "fingerprint", preview.get("fingerprint"), "confirmPending", true));
        var url = reports + "/" + report.get("id") + "/file";
        byte[] content = download(url, inspector.token());
        assertThat(new String(content, StandardCharsets.UTF_8)).contains("Данные ожидаются", "&lt;b&gt;", "Ключ")
                .doesNotContain("<b>номер 8</b>");
        var digest = HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(content));
        assertThat(digest).isEqualTo(report.at("/file/sha256").asText());
        create(path + "/evidence", detective.token(), evidenceData());
        assertThat(download(url, detective.token())).isEqualTo(content);
        call(get(url), analyst.token(), null, 403);
        var stored = db.queryForObject("select storage_path from attachments where report_id = ?",
                String.class, report.get("id").asLong());
        Files.writeString(storage.resolve(stored), "Изменённый документ");
        call(get(url), inspector.token(), null, 409);
    }

    @Test
    void hidesHypothesesFromInspectorUntilClosureIncludingPreviouslyApprovedFiles() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var inspector = employee(admin, "INSPECTOR");
        var path = "/api/cases/" + investigation(detective, inspector);
        var reports = path + "/reports";
        var hypothesis = Map.of("title", "Тайный ход", "description", "Скрытая дверь у кассы",
                "confidenceLevel", 0.9, "facts", List.of());
        call(post(path + "/graph"), detective.token(), Map.of("expectedVersion", 0,
                "relationships", List.of(), "hypothesis", hypothesis), 200);
        var options = Map.of("format", "TXT", "template", "CHRONOLOGY");
        var preview = call(post(reports + "/preview"), detective.token(), options, 200);
        var report = create(reports, detective.token(), Map.of("options", options, "fingerprint", preview.get("fingerprint")));
        var url = reports + "/" + report.get("id") + "/file";
        assertThat(call(post(reports + "/preview"), inspector.token(), options, 200).toString()).doesNotContain("Тайный ход");
        assertThat(read(reports, inspector.token()).isEmpty()).isTrue();
        call(get(url), inspector.token(), null, 404);
        change(path + "/status", inspector.token(), Map.of("status", "CLOSED", "version", 0));
        assertThat(new String(download(url, inspector.token()), StandardCharsets.UTF_8)).contains("Тайный ход");
        change(path + "/status", inspector.token(), Map.of("status", "IN_PROGRESS", "version", 1));
        call(get(url), inspector.token(), null, 404);
    }

    private byte[] download(String url, String token) throws Exception {
        var response = mvc.perform(get(url).header("Authorization", "Bearer " + token)).andReturn().getResponse();
        assertThat(response.getStatus()).isEqualTo(200);
        return response.getContentAsByteArray();
    }
}
