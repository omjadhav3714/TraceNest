package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiRequestCollectionRequest;
import com.tracenest.backend.dto.ApiRequestCollectionResponse;
import com.tracenest.backend.service.ApiRequestCollectionService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/collections")
public class ApiRequestCollectionController {

    private final ApiRequestCollectionService service;

    public ApiRequestCollectionController(
            ApiRequestCollectionService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<ApiRequestCollectionResponse> create(
            @Valid @RequestBody ApiRequestCollectionRequest request) {

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(service.create(request));
    }

    @GetMapping
    public List<ApiRequestCollectionResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    public ApiRequestCollectionResponse getById(
            @PathVariable UUID id) {
        return service.getById(id);
    }

    @PutMapping("/{id}")
    public ApiRequestCollectionResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody ApiRequestCollectionRequest request) {

        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> delete(@PathVariable UUID id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}