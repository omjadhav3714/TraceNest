package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiRequestExecutionResponse;
import com.tracenest.backend.service.ApiRequestExecutionService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api")
public class ApiRequestExecutionController {

    private final ApiRequestExecutionService service;

    public ApiRequestExecutionController(
            ApiRequestExecutionService service) {
        this.service = service;
    }

    @PostMapping("/saved-requests/{requestId}/execute")
public ApiRequestExecutionResponse execute(
        @PathVariable UUID requestId,
        @RequestParam(required = false) UUID environmentId) {

    return service.execute(requestId, environmentId);
}

    @GetMapping("/saved-requests/{requestId}/history")
    public List<ApiRequestExecutionResponse> getHistory(
            @PathVariable UUID requestId) {
        return service.getHistory(requestId);
    }

    @GetMapping("/request-executions/{executionId}")
    public ApiRequestExecutionResponse getExecution(
            @PathVariable UUID executionId) {
        return service.getById(executionId);
    }
}