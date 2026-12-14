package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiEnvironmentRequest;
import com.tracenest.backend.dto.ApiEnvironmentResponse;
import com.tracenest.backend.service.ApiEnvironmentService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/environments")
public class ApiEnvironmentController {

    private final ApiEnvironmentService service;

    public ApiEnvironmentController(ApiEnvironmentService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiEnvironmentResponse> create(
            @Valid @RequestBody ApiEnvironmentRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(request));
    }

    @GetMapping
    public List<ApiEnvironmentResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    public ApiEnvironmentResponse getById(
            @PathVariable UUID id) {

        return service.getById(id);
    }

    @PutMapping("/{id}")
    public ApiEnvironmentResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody ApiEnvironmentRequest request) {

        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(
            @PathVariable UUID id) {

        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}