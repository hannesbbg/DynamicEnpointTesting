package com.example.endpointtest;

import java.util.List;
import java.util.Map;

public record EndpointDefinition(
        String id,
        String description,
        String method,
        String baseUrl,
        String path,
        List<String> tags,
        Map<String, String> pathParams,
        Map<String, String> queryParams,
        Map<String, String> headers,
        String contentType,
        String body,
        Integer expectedStatus,
        List<String> requiredJsonPaths,
        Map<String, Object> expectedJsonValues,
        String expectedBody, //added
        ArrayExpectation arrayExpectation,
        Long maxResponseTimeMs,
        PagingSpec paging
) {
    public String resolvedMethod() {
        return (method != null && !method.isBlank()) ? method.trim().toUpperCase() : "GET";
    }

    public String resolvedContentType() {
        return (contentType != null && !contentType.isBlank()) ? contentType.trim() : "application/json";
    }

    public int resolvedExpectedStatus() {
        return expectedStatus != null ? expectedStatus : 200;
    }

    public String resolvedBaseUrl(String defaultBaseUrl) {
        return (baseUrl != null && !baseUrl.isBlank()) ? baseUrl.trim() : defaultBaseUrl;
    }

    public record ArrayExpectation(
            String arrayPath,
            Integer exactCount,
            Integer minCount,
            Integer maxCount
    ) {
        public String resolvedArrayPath() {
            return (arrayPath != null && !arrayPath.isBlank()) ? arrayPath.trim() : "$";
        }
    }

    public record PagingSpec(
            boolean enabled,
            String pageParam,
            String sizeParam,
            int pageSize,
            int maxPagesToCheck,
            String itemsPath,
            String totalElementsPath
    ) {
    }

    public record CatalogWrapper(
            String baseUrl,
            List<EndpointDefinition> endpoints
    ) {
    }
}
