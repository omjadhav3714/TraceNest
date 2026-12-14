
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiMonitorRequest;
import com.tracenest.backend.entity.ApiMonitor;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiMonitorRepository;
import com.tracenest.backend.repository.UserAccountRepository;
import com.tracenest.backend.security.UrlSafetyValidator;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ApiMonitorService {

    private final ApiMonitorRepository repository;
    private final UserAccountRepository userRepository;
    private final UrlSafetyValidator urlSafetyValidator;

    public ApiMonitorService(
            ApiMonitorRepository repository,
            UserAccountRepository userRepository,
            UrlSafetyValidator urlSafetyValidator) {

        this.repository = repository;
        this.userRepository = userRepository;
        this.urlSafetyValidator = urlSafetyValidator;
    }

    private UUID getCurrentUserId() {
        return UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );
    }

    private UserAccount getCurrentUser() {
        UUID userId = getCurrentUserId();

        return userRepository.findById(userId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));
    }

    @Transactional
    public ApiMonitor create(ApiMonitorRequest request) {

        urlSafetyValidator.validate(request.getUrl());

        ApiMonitor monitor = new ApiMonitor();

        monitor.setName(request.getName());
        monitor.setUrl(request.getUrl());
        monitor.setMethod(request.getMethod());
        monitor.setIntervalSeconds(request.getIntervalSeconds());
        monitor.setStatus("UNKNOWN");
        monitor.setOwner(getCurrentUser());

        return repository.save(monitor);
    }

    @Transactional(readOnly = true)
    public List<ApiMonitor> getAll() {

        return repository.findAllByOwner_IdOrderByCreatedAtDesc(
                getCurrentUserId()
        );
    }

    @Transactional(readOnly = true)
    public ApiMonitor getById(UUID id) {

        return repository.findByIdAndOwner_Id(
                        id,
                        getCurrentUserId()
                )
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "API monitor not found: " + id
                        ));
    }

    @Transactional
    public ApiMonitor update(UUID id, ApiMonitorRequest request) {

        urlSafetyValidator.validate(request.getUrl());

        ApiMonitor existing = getById(id);

        existing.setName(request.getName());
        existing.setUrl(request.getUrl());
        existing.setMethod(request.getMethod());
        existing.setIntervalSeconds(request.getIntervalSeconds());

        return repository.save(existing);
    }

    @Transactional
    public void delete(UUID id) {

        ApiMonitor existing = getById(id);
        repository.delete(existing);
    }
}
