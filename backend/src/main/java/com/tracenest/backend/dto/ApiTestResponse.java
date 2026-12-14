
package com.tracenest.backend.dto;

import java.util.List;
import java.util.Map;

public record ApiTestResponse(
        String requestUrl,
        String requestMethod,
        Integer statusCode,
        String statusText,
        Long responseTimeMs,
        Map<String, List<String>> responseHeaders,
        String responseBody,
        boolean responseBodyTruncated,
        String errorMessage
) {}
