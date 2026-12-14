
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.ApiTestRequest;
import com.tracenest.backend.dto.ApiTestResponse;
import com.tracenest.backend.service.ApiTestingService;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/testing")
public class ApiTestingController {

    private final ApiTestingService testingService;

    public ApiTestingController(ApiTestingService testingService) {
        this.testingService = testingService;
    }

    @PostMapping("/execute")
    public ApiTestResponse execute(
            @Valid @RequestBody ApiTestRequest request) {

        return testingService.execute(request);
    }
}
