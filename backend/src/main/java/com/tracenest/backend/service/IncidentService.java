
package com.tracenest.backend.service;

import com.tracenest.backend.dto.IncidentResponse;
import com.tracenest.backend.entity.ApiMonitor;
import com.tracenest.backend.entity.Incident;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiMonitorRepository;
import com.tracenest.backend.repository.IncidentRepository;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

import com.tracenest.backend.entity.UserNotification;
import com.tracenest.backend.repository.UserNotificationRepository;

@Service
public class IncidentService {

    private static final List<String> ACTIVE_STATUSES =
            List.of("OPEN", "ACKNOWLEDGED");

    private final IncidentRepository incidentRepository;
    private final ApiMonitorRepository monitorRepository;
    private final UserNotificationRepository notificationRepository;

    public IncidentService(
        IncidentRepository incidentRepository,
        ApiMonitorRepository monitorRepository,
        UserNotificationRepository notificationRepository) {

    this.incidentRepository = incidentRepository;
    this.monitorRepository = monitorRepository;
    this.notificationRepository = notificationRepository;
}

    // Automatic incident lifecycle

    @Transactional
    public void processMonitoringResult(
            UUID monitorId,
            String monitoringStatus,
            String errorMessage) {

        ApiMonitor monitor = monitorRepository.findById(monitorId)
                .orElseThrow(() ->
                        new IllegalStateException("Monitor not found: " + monitorId));

        var activeIncident =
                incidentRepository
                        .findFirstByMonitor_IdAndStatusInOrderByStartedAtDesc(
                                monitorId,
                                ACTIVE_STATUSES
                        );

        if ("DOWN".equalsIgnoreCase(monitoringStatus)) {

            if (activeIncident.isPresent()) {
                Incident incident = activeIncident.get();
                incident.setErrorMessage(truncate(errorMessage));
                incidentRepository.save(incident);

            } else {
                Incident incident = new Incident();
incident.setMonitor(monitor);
incident.setStatus("OPEN");
incident.setSeverity("HIGH");
incident.setErrorMessage(truncate(errorMessage));

Incident savedIncident = incidentRepository.save(incident);

createNotification(
        monitor,
        savedIncident,
        "INCIDENT_OPENED",
        "API is DOWN",
        "Monitor '" + monitor.getName()
                + "' is DOWN. " + truncate(errorMessage)
);
            }

        } else if ("UP".equalsIgnoreCase(monitoringStatus)) {

            if (activeIncident.isPresent()) {
                Incident incident = activeIncident.get();
incident.setStatus("RESOLVED");
incident.setResolvedAt(LocalDateTime.now());

Incident savedIncident = incidentRepository.save(incident);

createNotification(
        monitor,
        savedIncident,
        "INCIDENT_RESOLVED",
        "API has recovered",
        "Monitor '" + monitor.getName()
                + "' is back UP. The incident has been resolved."
);
            }
        }
    }

    // List all incidents belonging to the logged-in user

    @Transactional(readOnly = true)
    public List<IncidentResponse> getAllIncidents() {
        UUID ownerId = getCurrentUserId();

        return incidentRepository
                .findAllByMonitor_Owner_IdOrderByStartedAtDesc(ownerId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // List incidents for one of the user's monitors

    @Transactional(readOnly = true)
    public List<IncidentResponse> getMonitorIncidents(UUID monitorId) {
        UUID ownerId = getCurrentUserId();

        monitorRepository.findByIdAndOwner_Id(monitorId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("API monitor not found"));

        return incidentRepository
                .findAllByMonitor_IdAndMonitor_Owner_IdOrderByStartedAtDesc(
                        monitorId, ownerId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Get one incident

    @Transactional(readOnly = true)
    public IncidentResponse getIncident(UUID incidentId) {
        Incident incident = getOwnedIncident(incidentId);
        return toResponse(incident);
    }

    // Acknowledge an open incident

    @Transactional
    public IncidentResponse acknowledgeIncident(UUID incidentId) {
        Incident incident = getOwnedIncident(incidentId);

        if ("RESOLVED".equals(incident.getStatus())) {
            throw new ResponseStatusException(
                    HttpStatus.CONFLICT,
                    "Resolved incidents cannot be acknowledged"
            );
        }

        if ("OPEN".equals(incident.getStatus())) {
            incident.setStatus("ACKNOWLEDGED");
            incident.setAcknowledgedAt(LocalDateTime.now());
        }

        return toResponse(incidentRepository.save(incident));
    }

    // Manually resolve an incident

    @Transactional
    public IncidentResponse resolveIncident(UUID incidentId) {
        Incident incident = getOwnedIncident(incidentId);

        if (!"RESOLVED".equals(incident.getStatus())) {
            incident.setStatus("RESOLVED");
            incident.setResolvedAt(LocalDateTime.now());
            incidentRepository.save(incident);
        }

        return toResponse(incident);
    }

    private void createNotification(
        ApiMonitor monitor,
        Incident incident,
        String type,
        String title,
        String message) {

    UserNotification notification = new UserNotification();

    notification.setRecipient(monitor.getOwner());
    notification.setIncident(incident);
    notification.setType(type);
    notification.setTitle(title);
    notification.setMessage(message);

    notificationRepository.save(notification);
}

    private Incident getOwnedIncident(UUID incidentId) {
        UUID ownerId = getCurrentUserId();

        return incidentRepository
                .findByIdAndMonitor_Owner_Id(incidentId, ownerId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Incident not found"));
    }

    private UUID getCurrentUserId() {
        String principal = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(principal);
    }

    private IncidentResponse toResponse(Incident incident) {
        return new IncidentResponse(
                incident.getId(),
                incident.getMonitor().getId(),
                incident.getMonitor().getName(),
                incident.getStatus(),
                incident.getSeverity(),
                incident.getErrorMessage(),
                incident.getStartedAt(),
                incident.getAcknowledgedAt(),
                incident.getResolvedAt(),
                incident.getCreatedAt(),
                incident.getUpdatedAt()
        );
    }

    private String truncate(String message) {
        if (message == null || message.isBlank()) {
            return "API monitoring check failed";
        }

        return message.length() > 1000
                ? message.substring(0, 1000)
                : message;
    }
}
