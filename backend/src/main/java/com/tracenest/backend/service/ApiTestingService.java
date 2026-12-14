
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiTestRequest;
import com.tracenest.backend.dto.ApiTestResponse;
import com.tracenest.backend.security.UrlSafetyValidator;

import org.apache.hc.client5.http.classic.methods.HttpUriRequestBase;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.core5.http.ClassicHttpResponse;
import org.apache.hc.core5.http.Header;
import org.apache.hc.core5.http.HttpEntity;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;

import org.springframework.stereotype.Service;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

@Service
public class ApiTestingService {

    private static final int MAX_RESPONSE_SIZE = 2 * 1024 * 1024;

    private static final Set<String> BLOCKED_HEADERS = Set.of(
            "host",
            "content-length",
            "connection",
            "transfer-encoding",
            "expect",
            "upgrade",
            "proxy-authorization",
            "proxy-connection"
    );

    private final UrlSafetyValidator urlSafetyValidator;
    private final CloseableHttpClient httpClient;

    public ApiTestingService(
            UrlSafetyValidator urlSafetyValidator,
            CloseableHttpClient httpClient) {

        this.urlSafetyValidator = urlSafetyValidator;
        this.httpClient = httpClient;
    }

    public ApiTestResponse execute(ApiTestRequest request) {

        long startTime = System.nanoTime();

        try {
            String method = request.method().toUpperCase(Locale.ROOT);

            // Validate destination before making an outbound request.
            urlSafetyValidator.validate(request.url());

            HttpUriRequestBase httpRequest = new HttpUriRequestBase(
                    method,
                    URI.create(request.url())
            );

            httpRequest.setHeader(
                    "User-Agent",
                    "TraceNest-API-Client/1.0"
            );

            // Apply request-specific response timeout.
            httpRequest.setConfig(
                    RequestConfig.custom()
                            .setResponseTimeout(Timeout.ofSeconds(20))
                            .build()
            );

            // Add user-supplied headers.
            if (request.headers() != null) {

                if (request.headers().size() > 50) {
                    throw new IllegalArgumentException(
                            "Maximum 50 request headers are allowed");
                }

                for (Map.Entry<String, String> entry
                        : request.headers().entrySet()) {

                    String name = entry.getKey();
                    String value = entry.getValue();

                    if (name == null || value == null
                            || name.isBlank()
                            || name.length() > 100
                            || value.length() > 8000
                            || name.contains("\r")
                            || name.contains("\n")
                            || value.contains("\r")
                            || value.contains("\n")) {

                        throw new IllegalArgumentException(
                                "Invalid request header");
                    }

                    if (BLOCKED_HEADERS.contains(
                            name.toLowerCase(Locale.ROOT))) {

                        throw new IllegalArgumentException(
                                "This header cannot be set: " + name);
                    }

                    if (name.equalsIgnoreCase("user-agent")) {
                        httpRequest.setHeader(name, value);
                    } else {
                        httpRequest.addHeader(name, value);
                    }
                }
            }

            String body = request.body() == null ? "" : request.body();

            if (!method.equals("GET") && !method.equals("HEAD")) {
                httpRequest.setEntity(
                        new StringEntity(body, StandardCharsets.UTF_8)
                );
            }

            // Execute request and consume response within the handler.
            ExecutionResult executionResult = httpClient.execute(
                    httpRequest,
                    response -> readResponse(response)
            );

            long responseTime =
                    (System.nanoTime() - startTime) / 1_000_000;

            String responseBody = new String(
                    executionResult.responseBytes(),
                    StandardCharsets.UTF_8
            );

            return new ApiTestResponse(
                    request.url(),
                    method,
                    executionResult.statusCode(),
                    statusText(executionResult.statusCode()),
                    responseTime,
                    executionResult.headers(),
                    responseBody,
                    executionResult.truncated(),
                    null
            );

        } catch (Exception exception) {

            return errorResponse(
                    request,
                    (System.nanoTime() - startTime) / 1_000_000,
                    safeMessage(exception)
            );
        }
    }

    private ExecutionResult readResponse(ClassicHttpResponse response)
            throws java.io.IOException {

        byte[] responseBytes = new byte[0];
        boolean truncated = false;

        HttpEntity entity = response.getEntity();

        if (entity != null) {
            try (InputStream input = entity.getContent()) {
                ReadResult result = readLimited(
                        input,
                        MAX_RESPONSE_SIZE
                );

                responseBytes = result.bytes();
                truncated = result.truncated();
            }
        }

        Map<String, List<String>> responseHeaders =
                new TreeMap<>(String.CASE_INSENSITIVE_ORDER);

        for (Header header : response.getHeaders()) {
            responseHeaders
                    .computeIfAbsent(
                            header.getName(),
                            ignored -> new ArrayList<>()
                    )
                    .add(header.getValue());
        }

        return new ExecutionResult(
                response.getCode(),
                responseHeaders,
                responseBytes,
                truncated
        );
    }

    private ReadResult readLimited(InputStream input, int maxBytes)
            throws java.io.IOException {

        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int total = 0;
        int count;

        while (total < maxBytes
                && (count = input.read(
                        buffer,
                        0,
                        Math.min(buffer.length, maxBytes - total)
                )) != -1) {

            output.write(buffer, 0, count);
            total += count;
        }

        boolean truncated = total == maxBytes
                && input.read() != -1;

        return new ReadResult(output.toByteArray(), truncated);
    }

    private ApiTestResponse errorResponse(
            ApiTestRequest request,
            long responseTime,
            String error) {

        return new ApiTestResponse(
                request.url(),
                request.method(),
                null,
                null,
                responseTime,
                Map.of(),
                null,
                false,
                error
        );
    }

    private String safeMessage(Exception exception) {

        String message = exception.getMessage();

        if (message == null || message.isBlank()) {
            message = exception.getClass().getSimpleName();
        }

        return message.length() > 1000
                ? message.substring(0, 1000)
                : message;
    }

    private String statusText(int statusCode) {
        return switch (statusCode) {
            case 200 -> "OK";
            case 201 -> "Created";
            case 202 -> "Accepted";
            case 204 -> "No Content";
            case 301 -> "Moved Permanently";
            case 302 -> "Found";
            case 304 -> "Not Modified";
            case 400 -> "Bad Request";
            case 401 -> "Unauthorized";
            case 403 -> "Forbidden";
            case 404 -> "Not Found";
            case 405 -> "Method Not Allowed";
            case 409 -> "Conflict";
            case 422 -> "Unprocessable Entity";
            case 429 -> "Too Many Requests";
            case 500 -> "Internal Server Error";
            case 502 -> "Bad Gateway";
            case 503 -> "Service Unavailable";
            case 504 -> "Gateway Timeout";
            default -> "HTTP Response";
        };
    }

    private record ReadResult(byte[] bytes, boolean truncated) {}

    private record ExecutionResult(
            int statusCode,
            Map<String, List<String>> headers,
            byte[] responseBytes,
            boolean truncated
    ) {}
}
