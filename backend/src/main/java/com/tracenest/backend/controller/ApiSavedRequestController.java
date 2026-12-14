
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiSavedRequestRequest;
import com.tracenest.backend.dto.ApiSavedRequestResponse;
import com.tracenest.backend.service.ApiSavedRequestService;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/saved-requests")
public class ApiSavedRequestController {

    private final ApiSavedRequestService service;

    public ApiSavedRequestController(ApiSavedRequestService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ApiSavedRequestResponse create(
            @Valid @RequestBody ApiSavedRequestRequest request) {

        return service.create(request);
    }

    @GetMapping
    public List<ApiSavedRequestResponse> getAll() {
        return service.getAll();
    }

    @GetMapping("/{id}")
    public ApiSavedRequestResponse getById(@PathVariable UUID id) {
        return service.getById(id);
    }

    @PutMapping("/{id}")
    public ApiSavedRequestResponse update(
            @PathVariable UUID id,
            @Valid @RequestBody ApiSavedRequestRequest request) {

        return service.update(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }

    @GetMapping("/collection/{collectionId}")
public List<ApiSavedRequestResponse> getByCollection(
        @PathVariable UUID collectionId) {
    return service.getByCollection(collectionId);
}

@GetMapping("/unorganized")
public List<ApiSavedRequestResponse> getUnorganized() {
    return service.getUnorganized();
}

@PutMapping("/{requestId}/collection/{collectionId}")
public ApiSavedRequestResponse addToCollection(
        @PathVariable UUID requestId,
        @PathVariable UUID collectionId) {
    return service.addToCollection(requestId, collectionId);
}

@DeleteMapping("/{requestId}/collection")
public ApiSavedRequestResponse removeFromCollection(
        @PathVariable UUID requestId) {
    return service.removeFromCollection(requestId);
}
}
