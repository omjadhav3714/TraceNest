
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiRequestExecutionResponse;
import com.tracenest.backend.dto.ApiTestRequest;
import com.tracenest.backend.dto.ApiTestResponse;
import com.tracenest.backend.entity.ApiEnvironment;
import com.tracenest.backend.entity.ApiRequestExecution;
import com.tracenest.backend.entity.ApiSavedRequest;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiEnvironmentRepository;
import com.tracenest.backend.repository.ApiRequestExecutionRepository;
import com.tracenest.backend.repository.ApiSavedRequestRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ApiRequestExecutionService {

    private final ApiRequestExecutionRepository executionRepository;
    private final ApiSavedRequestRepository savedRequestRepository;
    private final ApiEnvironmentRepository environmentRepository;
    private final ApiTestingService apiTestingService;
    private final EnvironmentVariableResolver variableResolver;
    private final ObjectMapper objectMapper;

    public ApiRequestExecutionService(
            ApiRequestExecutionRepository executionRepository,
            ApiSavedRequestRepository savedRequestRepository,
            ApiEnvironmentRepository environmentRepository,
            ApiTestingService apiTestingService,
            EnvironmentVariableResolver variableResolver,
            ObjectMapper objectMapper) {

        this.executionRepository = executionRepository;
        this.savedRequestRepository = savedRequestRepository;
        this.environmentRepository = environmentRepository;
        this.apiTestingService = apiTestingService;
        this.variableResolver = variableResolver;
        this.objectMapper = objectMapper;
    }

    private UUID getCurrentUserId() {

        String userId = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(userId);
    }

    @Transactional
    public ApiRequestExecutionResponse execute(UUID requestId) {
        return execute(requestId, null);
    }

    @Transactional
    public ApiRequestExecutionResponse execute(
            UUID requestId,
            UUID environmentId) {

        UUID currentUserId = getCurrentUserId();

        // Only load saved requests owned by the current user.
        ApiSavedRequest savedRequest = savedRequestRepository
                .findByIdAndOwner_Id(requestId, currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Saved request not found: " + requestId
                ));

        ApiEnvironment environment = null;
        Map<String, String> variables = Map.of();

        if (environmentId != null) {

            // Only allow environments belonging to the current user.
            environment = environmentRepository
                    .findByIdAndOwner_Id(environmentId, currentUserId)
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Environment not found: " + environmentId
                    ));

            try {
                variables = objectMapper.readValue(
                        environment.getVariablesJson(),
                        new TypeReference<Map<String, String>>() {}
                );
            } catch (Exception exception) {
                throw new IllegalStateException(
                        "Unable to read environment variables",
                        exception
                );
            }
        }

        Map<String, String> savedHeaders;

        try {
            savedHeaders = objectMapper.readValue(
                    savedRequest.getHeadersJson(),
                    new TypeReference<Map<String, String>>() {}
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to read saved request headers",
                    exception
            );
        }

        // Resolve URL, headers and body using the selected environment.
        String resolvedUrl = variableResolver.resolve(
                savedRequest.getUrl(),
                variables
        );

        Map<String, String> resolvedHeaders =
                variableResolver.resolveHeaders(savedHeaders, variables);

        String resolvedBody = variableResolver.resolve(
                savedRequest.getBody(),
                variables
        );

        ApiTestRequest testRequest = new ApiTestRequest(
                resolvedUrl,
                savedRequest.getMethod(),
                resolvedHeaders,
                resolvedBody
        );

        // Reuse the existing API testing engine.
        ApiTestResponse result = apiTestingService.execute(testRequest);

        ApiRequestExecution execution = new ApiRequestExecution();

        execution.setSavedRequest(savedRequest);

        execution.setEnvironmentId(
                environment == null ? null : environment.getId()
        );

        execution.setEnvironmentName(
                environment == null ? null : environment.getName()
        );

        execution.setRequestMethod(result.requestMethod());
        execution.setRequestUrl(result.requestUrl());

        execution.setExecutionStatus(
                result.errorMessage() == null ? "COMPLETED" : "FAILED"
        );

        execution.setStatusCode(result.statusCode());
        execution.setResponseTimeMs(result.responseTimeMs());
        execution.setResponseBody(result.responseBody());

        execution.setResponseBodyTruncated(
                result.responseBodyTruncated()
        );

        execution.setErrorMessage(result.errorMessage());

        try {
            execution.setResponseHeadersJson(
                    objectMapper.writeValueAsString(
                            result.responseHeaders() == null
                                    ? Map.of()
                                    : result.responseHeaders()
                    )
            );
        } catch (Exception exception) {
            execution.setResponseHeadersJson("{}");
        }

        ApiRequestExecution savedExecution =
                executionRepository.save(execution);

        return toResponse(savedExecution);
    }

    @Transactional(readOnly = true)
    public List<ApiRequestExecutionResponse> getHistory(UUID requestId) {

        UUID currentUserId = getCurrentUserId();

        // Verify that the saved request belongs to the current user.
        savedRequestRepository
                .findByIdAndOwner_Id(requestId, currentUserId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Saved request not found: " + requestId
                ));

        return executionRepository
                .findTop50BySavedRequest_IdAndSavedRequest_Owner_IdOrderByExecutedAtDesc(
                        requestId,
                        currentUserId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApiRequestExecutionResponse getById(UUID executionId) {

        UUID currentUserId = getCurrentUserId();

        // Execution access is restricted through saved request ownership.
        ApiRequestExecution execution = executionRepository
                .findByIdAndSavedRequest_Owner_Id(
                        executionId,
                        currentUserId
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Execution not found: " + executionId
                ));

        return toResponse(execution);
    }

    private ApiRequestExecutionResponse toResponse(
            ApiRequestExecution execution) {

        Map<String, List<String>> headers;

        try {
            headers = objectMapper.readValue(
                    execution.getResponseHeadersJson(),
                    new TypeReference<Map<String, List<String>>>() {}
            );
        } catch (Exception exception) {
            headers = Map.of();
        }

        return new ApiRequestExecutionResponse(
                execution.getId(),
                execution.getSavedRequest().getId(),
                execution.getEnvironmentId(),
                execution.getEnvironmentName(),
                execution.getRequestMethod(),
                execution.getRequestUrl(),
                execution.getExecutionStatus(),
                execution.getStatusCode(),
                execution.getResponseTimeMs(),
                headers,
                execution.getResponseBody(),
                execution.isResponseBodyTruncated(),
                execution.getErrorMessage(),
                execution.getExecutedAt()
        );
    }
}
