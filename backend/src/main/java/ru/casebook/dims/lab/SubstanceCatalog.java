package ru.casebook.dims.lab;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.ObjectReader;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ru.casebook.dims.api.ApiException;

import java.net.URI;
import java.net.http.HttpClient;
import java.time.Duration;
import java.util.List;

@Component
class SubstanceCatalog {
    private static final Duration TIMEOUT = Duration.ofSeconds(2);
    private static final int MAX_BYTES = 256 * 1024;
    private final RestClient client;
    private final URI endpoint;
    private final ObjectReader reader;

    record Entry(String name, String description) {
        Entry {
            if (name == null || name.isBlank() || name.length() > 120 || description == null
                    || description.isBlank() || description.length() > 2000) {
                throw new IllegalArgumentException("Invalid substance");
            }
        }
    }

    SubstanceCatalog(@Value("${dims.substances-url}") String address, RestClient.Builder builder, ObjectMapper json) {
        endpoint = address.isBlank() ? null : URI.create(address);
        if (endpoint != null && (!"https".equalsIgnoreCase(endpoint.getScheme()) || endpoint.getHost() == null
                || endpoint.getUserInfo() != null || endpoint.getFragment() != null)) {
            throw new IllegalArgumentException("DIMS_SUBSTANCES_URL must be an HTTPS endpoint without credentials");
        }
        var http = HttpClient.newBuilder().connectTimeout(TIMEOUT).followRedirects(HttpClient.Redirect.NEVER).build();
        var factory = new JdkClientHttpRequestFactory(http);
        factory.setReadTimeout(TIMEOUT);
        client = builder.requestFactory(factory).build();
        reader = json.readerForListOf(Entry.class).with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS);
    }

    List<Entry> entries() {
        if (endpoint == null) return List.of();
        try {
            return client.get().uri(endpoint).accept(MediaType.APPLICATION_JSON).exchange((request, response) -> {
                var type = response.getHeaders().getContentType();
                if (response.getStatusCode().value() != 200 || type == null || !MediaType.APPLICATION_JSON.isCompatibleWith(type)) {
                    throw unavailable();
                }
                byte[] body = response.getBody().readNBytes(MAX_BYTES + 1);
                if (body.length > MAX_BYTES) throw unavailable();
                List<Entry> items = reader.readValue(body);
                if (items == null || items.size() > 1000 || items.stream().anyMatch(java.util.Objects::isNull)) {
                    throw unavailable();
                }
                return items;
            });
        } catch (RestClientException | IllegalArgumentException e) {
            throw unavailable();
        }
    }

    private ApiException unavailable() {
        return new ApiException(HttpStatus.BAD_GATEWAY, "CATALOG_UNAVAILABLE",
                "Справочник веществ недоступен. Заключение можно отправить без него.");
    }
}
