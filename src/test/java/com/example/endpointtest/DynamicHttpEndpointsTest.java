package com.example.endpointtest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.Configuration;
import com.jayway.jsonpath.JsonPath;
import com.jayway.jsonpath.Option;
import com.jayway.jsonpath.PathNotFoundException;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DynamicTest;
import org.junit.jupiter.api.TestFactory;

import java.io.IOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.fail;
import static org.junit.jupiter.api.DynamicTest.dynamicTest;

class DynamicHttpEndpointsTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Configuration JSON_PATH_CONFIG = Configuration.defaultConfiguration()
            .addOptions(Option.DEFAULT_PATH_LEAF_TO_NULL);

    private static EndpointTestConfig config;
    private static List<EndpointDefinition> endpoints;
    private static HttpClient httpClient;

    @BeforeAll
    static void setup() {
        config = EndpointTestConfig.fromSystemProperties();
        endpoints = new EndpointCatalogLoader().load(config.catalogLocation());
        httpClient = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.NORMAL)
                .connectTimeout(Duration.ofSeconds(10))
                .build();
    }

    @TestFactory
    Stream<DynamicTest> testSelectedEndpoints() {
        List<EndpointDefinition> selected = endpoints.stream()
                .filter(config::matches)
                .toList();

        assertThat(selected)
                .withFailMessage("Keine Endpunkte für Filter (include=%s, tags=%s) gefunden.",
                        config.includedIds(), config.includedTags())
                .isNotEmpty();

        return selected.stream()
                .map(ep -> dynamicTest(
                        String.format("[%s] %s %s (%s)",
                                ep.id(),
                                ep.resolvedMethod(),
                                ep.path(),
                                ep.resolvedBaseUrl(config.baseUrl())),
                        () -> executeSingleEndpointTest(ep)
                ));
    }

    private void executeSingleEndpointTest(EndpointDefinition ep) throws Throwable {
        String method = ep.resolvedMethod();
        URI uri = buildUri(ep.resolvedBaseUrl(config.baseUrl()), ep.path(), ep.pathParams(), ep.queryParams());

        try {
            TimedResponse timedResponse = sendRequest(ep, uri);
            HttpResponse<String> response = timedResponse.response();

            String body = response.body() != null ? response.body() : "";
            String bodyPreview = body.length() > 300 ? body.substring(0, 300) + "..." : body;

            assertThat(response.statusCode())
                    .as("HTTP-Status für %s [%s %s] (Body: %s)", ep.id(), method, uri, bodyPreview)
                    .isEqualTo(ep.resolvedExpectedStatus());

            if (ep.maxResponseTimeMs() != null) {
                assertThat(timedResponse.elapsedMs())
                        .as("Antwortzeit in ms für %s [%s %s]", ep.id(), method, uri)
                        .isLessThanOrEqualTo(ep.maxResponseTimeMs());
            }

            if (body.isBlank()) {
                assertThat(ep.requiredJsonPaths())
                        .as("Body ist leer, requiredJsonPaths für %s können nicht geprüft werden", ep.id())
                        .isNullOrEmpty();
                assertThat(ep.expectedJsonValues())
                        .as("Body ist leer, expectedJsonValues für %s können nicht geprüft werden", ep.id())
                        .isNullOrEmpty();
                assertThat(ep.arrayExpectations())
                        .as("Body ist leer, arrayExpectations für %s können nicht geprüft werden", ep.id())
                        .isNullOrEmpty();
            } else {
                if (ep.expectedBody() != null) {
                    assertThat(body)
                            .as("Body für %s [%s %s] (erwartet: %s, erhalten: %s)",
                                    ep.id(), method, uri, ep.expectedBody(), body)
                            .startsWithIgnoringCase(ep.expectedBody());
                } else {
                    OBJECT_MAPPER.readTree(body);
                    Object document = JSON_PATH_CONFIG.jsonProvider().parse(body);

                    if (ep.requiredJsonPaths() != null) {
                        for (String jsonPath : ep.requiredJsonPaths()) {
                            assertJsonPathExists(document, jsonPath, ep.id());
                        }
                    }

                    if (ep.expectedJsonValues() != null) {
                        assertJsonPathValues(document, ep.expectedJsonValues(), ep.id());
                    }

                    if (ep.arrayExpectations() != null) {
                        for (EndpointDefinition.ArrayExpectation exp : ep.arrayExpectations()) {
                            validateArrayExpectation(ep, document, exp);
                        }
                    }

                    if ("GET".equals(method) && ep.paging() != null && ep.paging().enabled()) {
                        validatePaging(ep, document);
                    }
                }
            }

            System.out.printf("[OK]   %-6s %-65s (Status: %d, %d ms) - %s%n",
                    method, uri, response.statusCode(), timedResponse.elapsedMs(), ep.id());
        } catch (Throwable ex) {
            System.out.printf("[FAIL] %-6s %-65s -> %s%n",
                    method, uri, ex.getMessage());
            throw ex;
        }
    }

    private void validateArrayExpectation(EndpointDefinition ep, Object document, EndpointDefinition.ArrayExpectation exp) {
        String path = exp.resolvedArrayPath();
        List<?> items = readList(document, path, ep.id());
        int actualSize = items.size();

        if (exp.exactCount() != null) {
            assertThat(actualSize)
                    .as("Exakte Array-Größe unter '%s' bei '%s'", path, ep.id())
                    .isEqualTo(exp.exactCount());
        }
        if (exp.minCount() != null) {
            assertThat(actualSize)
                    .as("Mindest-Array-Größe unter '%s' bei '%s'", path, ep.id())
                    .isGreaterThanOrEqualTo(exp.minCount());
        }
        if (exp.maxCount() != null) {
            assertThat(actualSize)
                    .as("Maximal-Array-Größe unter '%s' bei '%s'", path, ep.id())
                    .isLessThanOrEqualTo(exp.maxCount());
        }
    }

    private void validatePaging(EndpointDefinition ep, Object firstPageDoc) throws IOException, InterruptedException {
        EndpointDefinition.PagingSpec paging = ep.paging();
        List<?> firstItems = readList(firstPageDoc, paging.itemsPath(), ep.id());
        assertThat(firstItems)
                .as("Seitenelemente unter %s für %s", paging.itemsPath(), ep.id())
                .hasSizeLessThanOrEqualTo(paging.pageSize());

        Number totalElements = readNumber(firstPageDoc, paging.totalElementsPath());
        if (totalElements != null && totalElements.longValue() > paging.pageSize() && paging.maxPagesToCheck() > 1) {
            Map<String, String> nextParams = new LinkedHashMap<>();
            if (ep.queryParams() != null) {
                nextParams.putAll(ep.queryParams());
            }
            nextParams.put(paging.pageParam(), "1");
            nextParams.put(paging.sizeParam(), String.valueOf(paging.pageSize()));

            URI nextUri = buildUri(ep.resolvedBaseUrl(config.baseUrl()), ep.path(), ep.pathParams(), nextParams);
            TimedResponse page2Timed = sendRequest(ep, nextUri);
            assertThat(page2Timed.response().statusCode()).isEqualTo(ep.resolvedExpectedStatus());

            Object page2Doc = JSON_PATH_CONFIG.jsonProvider().parse(page2Timed.response().body());
            List<?> page2Items = readList(page2Doc, paging.itemsPath(), ep.id());
            assertThat(page2Items).isNotNull();
        }
    }

    private TimedResponse sendRequest(EndpointDefinition ep, URI uri)
            throws IOException, InterruptedException {
        String httpMethod = ep.resolvedMethod();

        HttpRequest.BodyPublisher bodyPublisher = switch (httpMethod) {
            case "POST", "PUT", "PATCH" -> HttpRequest.BodyPublishers.ofString(
                    ep.body() != null ? ep.body() : "",
                    StandardCharsets.UTF_8
            );
            case "DELETE" -> (ep.body() != null && !ep.body().isBlank())
                    ? HttpRequest.BodyPublishers.ofString(ep.body(), StandardCharsets.UTF_8)
                    : HttpRequest.BodyPublishers.noBody();
            default -> HttpRequest.BodyPublishers.noBody();
        };

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(uri)
                .timeout(Duration.ofSeconds(20))
                .method(httpMethod, bodyPublisher);

        if (config.bearerToken() != null) {
            builder.header("Authorization", "Bearer " + config.bearerToken());
        }

        boolean sendsBody = "POST".equals(httpMethod) || "PUT".equals(httpMethod) || "PATCH".equals(httpMethod)
                || ("DELETE".equals(httpMethod) && ep.body() != null && !ep.body().isBlank());
        boolean hasExplicitContentType = ep.headers() != null
                && ep.headers().keySet().stream().anyMatch(k -> k.equalsIgnoreCase("Content-Type"));
        if (sendsBody && !hasExplicitContentType) {
            builder.header("Content-Type", ep.resolvedContentType());
        }

        if (ep.headers() != null) {
            ep.headers().forEach(builder::header);
        }

        long startNs = System.nanoTime();
        HttpResponse<String> response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString());
        long elapsedMs = (System.nanoTime() - startNs) / 1_000_000L;

        return new TimedResponse(response, elapsedMs);
    }

    private URI buildUri(String baseUrl,
                         String path,
                         Map<String, String> pathParams,
                         Map<String, String> queryParams) {
        String normalizedBase = baseUrl.endsWith("/") ? baseUrl.substring(0, baseUrl.length() - 1) : baseUrl;
        String normalizedPath = path.startsWith("/") ? path : "/" + path;

        if (pathParams != null) {
            for (Map.Entry<String, String> entry : pathParams.entrySet()) {
                String encodedVal = URLEncoder.encode(entry.getValue(), StandardCharsets.UTF_8);
                normalizedPath = normalizedPath.replace("{" + entry.getKey() + "}", encodedVal);
            }
        }

        String fullUrl = normalizedBase + normalizedPath;
        if (queryParams != null && !queryParams.isEmpty()) {
            String queryString = queryParams.entrySet().stream()
                    .map(e -> URLEncoder.encode(e.getKey(), StandardCharsets.UTF_8) + "="
                            + URLEncoder.encode(e.getValue(), StandardCharsets.UTF_8))
                    .collect(Collectors.joining("&"));
            fullUrl = fullUrl + (fullUrl.contains("?") ? "&" : "?") + queryString;
        }

        return URI.create(fullUrl);
    }

    private void assertJsonPathExists(Object doc, String jsonPath, String endpointId) {
        try {
            JsonPath.using(JSON_PATH_CONFIG).parse(doc).read(jsonPath);
        } catch (PathNotFoundException ex) {
            fail(String.format("Pfad '%s' fehlt in Antwort von Endpunkt '%s'", jsonPath, endpointId));
        }
    }

    private void assertJsonPathValues(Object doc, Map<String, Object> expectedValues, String endpointId) {
        for (Map.Entry<String, Object> entry : expectedValues.entrySet()) {
            String jsonPath = entry.getKey();
            Object expected = entry.getValue();

            Object actual;
            try {
                actual = JsonPath.using(JSON_PATH_CONFIG).parse(doc).read(jsonPath);
            } catch (PathNotFoundException ex) {
                fail(String.format("Pfad '%s' fehlt in Antwort von Endpunkt '%s'", jsonPath, endpointId));
                return;
            }

            if (expected == null) {
                assertThat(actual)
                        .as("Wert unter '%s' bei '%s' sollte null sein", jsonPath, endpointId)
                        .isNull();
            } else if ("{}".equals(expected)) {
                assertThat(actual)
                        .as("Wert unter '%s' bei '%s' sollte ein leeres Objekt ({}) sein", jsonPath, endpointId)
                        .isInstanceOf(Map.class);
                assertThat((Map<?, ?>) actual)
                        .as("Objekt unter '%s' bei '%s' sollte leer sein", jsonPath, endpointId)
                        .isEmpty();
            } else if ("[]".equals(expected)) {
                assertThat(actual)
                        .as("Wert unter '%s' bei '%s' sollte ein leeres Array ([]) sein", jsonPath, endpointId)
                        .isInstanceOf(List.class);
                assertThat((List<?>) actual)
                        .as("Array unter '%s' bei '%s' sollte leer sein", jsonPath, endpointId)
                        .isEmpty();
            } else if (expected instanceof Number expectedNum && actual instanceof Number actualNum) {
                assertThat(actualNum.doubleValue())
                        .as("Zahlenwert unter '%s' bei '%s'", jsonPath, endpointId)
                        .isEqualTo(expectedNum.doubleValue());
            } else {
                assertThat(actual)
                        .as("Wert unter '%s' bei '%s'", jsonPath, endpointId)
                        .isEqualTo(expected);
            }
        }
    }

    private List<?> readList(Object doc, String jsonPath, String endpointId) {
        try {
            Object val = JsonPath.using(JSON_PATH_CONFIG).parse(doc).read(jsonPath);
            assertThat(val)
                    .as("Erwarte Liste unter '%s' bei '%s'", jsonPath, endpointId)
                    .isInstanceOf(List.class);
            return (List<?>) val;
        } catch (PathNotFoundException ex) {
            fail(String.format("Listen-Pfad '%s' fehlt bei '%s'", jsonPath, endpointId));
            return List.of();
        }
    }

    private Number readNumber(Object doc, String jsonPath) {
        if (jsonPath == null || jsonPath.isBlank()) {
            return null;
        }
        try {
            Object val = JsonPath.using(JSON_PATH_CONFIG).parse(doc).read(jsonPath);
            return (val instanceof Number n) ? n : null;
        } catch (PathNotFoundException ex) {
            return null;
        }
    }

    private record TimedResponse(HttpResponse<String> response, long elapsedMs) {
    }
}