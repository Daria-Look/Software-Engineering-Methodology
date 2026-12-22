package ru.casebook.dims;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.mock.web.MockMultipartFile;

import java.nio.file.Files;
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;

class EvidenceTest extends ApiTest {
    @Test
    void keepsDescriptionHistoryAndRejectsCrossCaseAndOutdatedUpdates() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var assistant = employee(admin, "ASSISTANT");
        long id = investigation(detective, assistant);
        var path = "/api/cases/" + id + "/evidence";
        var fields = evidenceData();
        fields.put("clientRequestId", UUID.randomUUID().toString());
        var first = create(path, assistant.token(), fields);
        assertThat(create(path, assistant.token(), fields)).isEqualTo(first);
        var detail = path + "/" + first.get("id").asLong();
        fields.put("description", "Синяя лента на рукоятке");
        fields.put("version", 0);
        var changed = change(detail, detective.token(), fields);
        assertThat(changed.path("version").asLong()).isOne();
        call(put(detail), assistant.token(), fields, 409);
        var history = read(detail + "/history", detective.token());
        assertThat(history.size()).isEqualTo(2);
        assertThat(history.at("/1/revision").asLong()).isOne();
        assertThat(history.at("/0/changedBy").asLong()).isEqualTo(detective.id());
        assertThat(read(path + "?q=лента", detective.token()).size()).isOne();
        assertThat(read(path + "?q=ножницы", detective.token()).size()).isZero();
        var other = investigation(detective);
        call(get("/api/cases/" + other + "/evidence/" + first.get("id")), detective.token(), null, 404);
        fields.put("coordinates", Map.of("latitude", -93, "longitude", 40));
        call(post(path), assistant.token(), fields, 400);
    }

    @Test
    void rollsBackFilesAndRowsTogetherAndRestrictsDownloads() throws Exception {
        var admin = login("admin");
        var detective = employee(admin, "DETECTIVE");
        var outsider = employee(admin, "DETECTIVE");
        var id = investigation(detective);
        var path = "/api/cases/" + id + "/evidence";
        var meta = new MockMultipartFile("request", "", "application/json", json.writeValueAsBytes(evidenceData()));
        var valid = new MockMultipartFile("files", "Опись.txt", "text/plain", "Протокол".getBytes(java.nio.charset.StandardCharsets.UTF_8));
        var invalid = new MockMultipartFile("files", "photo.jpg", "image/jpeg", "not a photo".getBytes());
        long before = fileCount();
        call(multipart(path).file(meta).file(valid).file(invalid), detective.token(), null, 400);
        assertThat(fileCount()).isEqualTo(before);
        assertThat(read(path, detective.token()).size()).isZero();
        var item = call(multipart(path).file(meta).file(valid), detective.token(), null, 201);
        var url = path + "/" + item.get("id") + "/files/" + item.at("/files/0/id");
        call(get(url), outsider.token(), null, 404);
        assertThat(download(url, detective.token())).isEqualTo(valid.getBytes());
        assertThat(item.at("/files/0/sha256").asText()).hasSize(64);
        call(multipart(path).file(meta).file(invalid), detective.token(), null, 400);
        assertThat(fileCount()).isEqualTo(before + 1);
        var update = evidenceData();
        update.put("version", item.get("version"));
        update.put("description", "Вторая опись");
        var part = new MockMultipartFile("request", "", "application/json", json.writeValueAsBytes(update));
        var detail = path + "/" + item.get("id");
        var replace = multipart(HttpMethod.PUT, detail).file(part).file(valid);
        call(replace, detective.token(), null, 200);
        var saved = read(detail, detective.token());
        assertThat(saved.get("description").asText()).isEqualTo("Вторая опись");
        assertThat(saved.get("files").size()).isEqualTo(2);
        assertThat(download(url, detective.token())).isEqualTo(valid.getBytes());
    }

    private long fileCount() throws Exception {
        try (var paths = Files.walk(storage)) {
            return paths.filter(Files::isRegularFile).count();
        }
    }
}
