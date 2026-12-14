
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.IncidentResponse;
import com.tracenest.backend.service.IncidentService;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/incidents")
public class IncidentController {

    private final IncidentService incidentService;

    public IncidentController(IncidentService incidentService) {
        this.incidentService = incidentService;
    }

    // Get all incidents for the logged-in user
    @GetMapping
    public List<IncidentResponse> getAllIncidents() {
        return incidentService.getAllIncidents();
    }

    // Get incidents for a specific monitor
    @GetMapping("/monitor/{monitorId}")
    public List<IncidentResponse> getMonitorIncidents(
            @PathVariable UUID monitorId) {

        return incidentService.getMonitorIncidents(monitorId);
    }

    // Get one incident
    @GetMapping("/{incidentId}")
    public IncidentResponse getIncident(
            @PathVariable UUID incidentId) {

        return incidentService.getIncident(incidentId);
    }

    // Acknowledge an incident
    @PatchMapping("/{incidentId}/acknowledge")
    public IncidentResponse acknowledgeIncident(
            @PathVariable UUID incidentId) {

        return incidentService.acknowledgeIncident(incidentId);
    }

    // Manually resolve an incident
    @PatchMapping("/{incidentId}/resolve")
    public IncidentResponse resolveIncident(
            @PathVariable UUID incidentId) {

        return incidentService.resolveIncident(incidentId);
    }
}
