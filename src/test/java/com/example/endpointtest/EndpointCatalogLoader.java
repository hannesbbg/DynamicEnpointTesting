package com.example.endpointtest;

import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;

import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;

public class EndpointCatalogLoader {

    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory())
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    public List<EndpointDefinition> load(String location) {
        try (InputStream in = openStream(location)) {
            if (in == null) {
                throw new IllegalStateException("Endpunkt-Katalog nicht gefunden: " + location);
            }
            EndpointDefinition.CatalogWrapper wrapper =
                    yamlMapper.readValue(in, EndpointDefinition.CatalogWrapper.class);
            List<EndpointDefinition> rawList = wrapper.endpoints() != null ? wrapper.endpoints() : List.of();
            String catalogBaseUrl = (wrapper.baseUrl() != null && !wrapper.baseUrl().isBlank())
                    ? wrapper.baseUrl().trim()
                    : null;

            if (catalogBaseUrl == null) {
                return rawList;
            }

            return rawList.stream()
                    .map(ep -> (ep.baseUrl() == null || ep.baseUrl().isBlank())
                            ? new EndpointDefinition(
                            ep.id(), ep.description(), ep.method(), catalogBaseUrl,
                            ep.path(), ep.tags(), ep.pathParams(), ep.queryParams(),
                            ep.headers(), ep.contentType(), ep.body(), ep.expectedStatus(),
                            ep.requiredJsonPaths(), ep.expectedJsonValues(), ep.expectedBody(),
                            ep.arrayExpectations(), ep.maxResponseTimeMs(), ep.paging())
                            : ep)
                    .toList();
        } catch (IOException e) {
            throw new IllegalStateException("Fehler beim Lesen von " + location, e);
        }
    }

    private InputStream openStream(String location) throws IOException {
        if (location.startsWith("classpath:")) {
            String resourcePath = location.substring("classpath:".length());
            if (resourcePath.startsWith("/")) {
                resourcePath = resourcePath.substring(1);
            }
            return getClass().getClassLoader().getResourceAsStream(resourcePath);
        }
        return new FileInputStream(location);
    }
}