package com.example.endpointtest;

import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public record EndpointTestConfig(
        String baseUrl,
        String catalogLocation,
        Set<String> includedIds,
        Set<String> includedTags,
        String bearerToken
) {
    public static EndpointTestConfig fromSystemProperties() {
        String baseUrl = firstNonBlank(
                System.getProperty("target.baseUrl"),
                System.getenv("TARGET_BASE_URL"),
                "http://localhost:8080"
        );
        String catalog = firstNonBlank(
                System.getProperty("endpoints.file"),
                System.getenv("ENDPOINTS_FILE"),
                "classpath:endpoints.yml"
        );
        Set<String> ids = parseCsvSet(System.getProperty("endpoints.include"));
        Set<String> tags = parseCsvSet(System.getProperty("endpoints.tags"));
        String token = firstNonBlank(
                System.getProperty("auth.bearerToken"),
                System.getenv("AUTH_BEARER_TOKEN"),
                null
        );
        return new EndpointTestConfig(baseUrl, catalog, ids, tags, token);
    }

    public boolean matches(EndpointDefinition ep) {
        if (!includedIds.isEmpty() && !includedIds.contains(ep.id())) {
            return false;
        }
        if (!includedTags.isEmpty()) {
            List<String> epTags = ep.tags() != null ? ep.tags() : List.of();
            boolean hasMatchingTag = epTags.stream().anyMatch(includedTags::contains);
            if (!hasMatchingTag) {
                return false;
            }
        }
        return true;
    }

    private static Set<String> parseCsvSet(String value) {
        if (value == null || value.isBlank()) {
            return Collections.emptySet();
        }
        return Set.of(value.split(",")).stream()
                .map(String::trim)
                .filter(s -> !s.isEmpty())
                .collect(Collectors.toSet());
    }

    private static String firstNonBlank(String... candidates) {
        for (String c : candidates) {
            if (c != null && !c.isBlank()) {
                return c.trim();
            }
        }
        return null;
    }
}
