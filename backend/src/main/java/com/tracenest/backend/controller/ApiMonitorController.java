
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiMonitorRequest;
import com.tracenest.backend.entity.ApiMonitor;
import com.tracenest.backend.service.ApiMonitorService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

import com.tracenest.backend.dto.ApiMonitorResponse;

@RestController
@RequestMapping("/api/monitors")
public class ApiMonitorController {

    private final ApiMonitorService service;

    public ApiMonitorController(ApiMonitorService service) {
        this.service = service;
    }

@PostMapping
@ResponseStatus(HttpStatus.CREATED)
public ApiMonitorResponse create(
        @Valid @RequestBody ApiMonitorRequest request) {
    return service.create(request);
}

@GetMapping
public List<ApiMonitorResponse> getAll() {
    return service.getAll();
}

@GetMapping("/{id}")
public ApiMonitorResponse getById(@PathVariable UUID id) {
    return service.getByIdResponse(id);
}
    

@PutMapping("/{id}")
public ApiMonitorResponse update(
        @PathVariable UUID id,
        @Valid @RequestBody ApiMonitorRequest request) {
    return service.update(id, request);
}

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID id) {
        service.delete(id);
    }
}
