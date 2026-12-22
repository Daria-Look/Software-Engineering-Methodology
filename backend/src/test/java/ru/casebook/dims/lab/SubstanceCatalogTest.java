package ru.casebook.dims.lab;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.web.client.RestClient;
import ru.casebook.dims.api.ApiException;

import java.net.SocketTimeoutException;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.*;

class SubstanceCatalogTest {
    private static final String ENDPOINT = "https://localhost/substances";
    private static final String ENTRIES = """
            [{"name":"Графит","description":"Серый минерал"}]
            """;

    private SubstanceCatalog catalog(String endpoint, ClientHttpRequestInterceptor response) {
        return new SubstanceCatalog(endpoint, RestClient.builder().requestInterceptor(response), new ObjectMapper());
    }

    private MockClientHttpResponse reply(HttpStatus status, String body) {
        var response = new MockClientHttpResponse(body.getBytes(UTF_8), status);
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);
        return response;
    }

    @Test
    void skipsTheRequestWhenThereIsNoProvider() {
        var catalog = catalog("", (request, body, chain) -> fail("Unexpected catalog request"));
        assertThat(catalog.entries()).isEmpty();
    }

    @Test
    void readsOnlyTheConfiguredCatalogWithoutSendingAnyInvestigationData() {
        var catalog = catalog(ENDPOINT, (request, body, chain) -> {
            assertThat(request.getURI().toString()).isEqualTo(ENDPOINT);
            assertThat(request.getMethod()).isEqualTo(HttpMethod.GET);
            assertThat(request.getHeaders()).doesNotContainKeys(HttpHeaders.AUTHORIZATION, HttpHeaders.COOKIE);
            assertThat(body).isEmpty();
            return reply(HttpStatus.OK, ENTRIES);
        });
        assertThat(catalog.entries()).containsExactly(new SubstanceCatalog.Entry("Графит", "Серый минерал"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"http://localhost", "https://name@localhost", "/substances"})
    void rejectsUnusableConfiguration(String endpoint) {
        assertThatIllegalArgumentException().isThrownBy(() -> catalog(endpoint, (r, b, c) -> fail()));
    }

    @ParameterizedTest
    @ValueSource(strings = {"timeout", "error", "redirect", "html", "tooLarge", "emptyName", "malformed", "null"})
    void convertsProviderErrorsToARetryableResponse(String failure) {
        var catalog = catalog(ENDPOINT, (request, body, chain) -> switch (failure) {
            case "timeout" -> throw new SocketTimeoutException();
            case "error" -> reply(HttpStatus.SERVICE_UNAVAILABLE, "maintenance");
            case "redirect" -> reply(HttpStatus.FOUND, ENTRIES);
            case "html" -> {
                var response = reply(HttpStatus.OK, ENTRIES);
                response.getHeaders().setContentType(MediaType.TEXT_HTML);
                yield response;
            }
            case "tooLarge" -> reply(HttpStatus.OK, " ".repeat(256 * 1024) + ENTRIES);
            case "emptyName" -> reply(HttpStatus.OK, ENTRIES.replace("Графит", " "));
            case "null" -> reply(HttpStatus.OK, "[null]");
            default -> reply(HttpStatus.OK, "[");
        });
        assertThatThrownBy(catalog::entries).isInstanceOf(ApiException.class)
                .hasMessageContaining("Справочник веществ недоступен");
    }
}
