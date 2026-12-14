
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiEnvironmentRequest;
import com.tracenest.backend.dto.ApiEnvironmentResponse;
import com.tracenest.backend.entity.ApiEnvironment;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiEnvironmentRepository;
import com.tracenest.backend.repository.UserAccountRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.ObjectMapper;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ApiEnvironmentService {

    private final ApiEnvironmentRepository repository;
    private final UserAccountRepository userAccountRepository;
    private final ObjectMapper objectMapper;

    public ApiEnvironmentService(
            ApiEnvironmentRepository repository,
            UserAccountRepository userAccountRepository,
            ObjectMapper objectMapper) {

        this.repository = repository;
        this.userAccountRepository = userAccountRepository;
        this.objectMapper = objectMapper;
    }

    private UUID getCurrentUserId() {
        String userId = SecurityContextHolder.getContext()
                .getAuthentication()
                .getName();

        return UUID.fromString(userId);
    }

    private UserAccount getCurrentUser() {
        return userAccountRepository.findById(getCurrentUserId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User account not found"
                ));
    }

    @Transactional
    public ApiEnvironmentResponse create(ApiEnvironmentRequest request) {

        ApiEnvironment environment = new ApiEnvironment();

        environment.setOwner(getCurrentUser());

        applyRequest(environment, request);

        return toResponse(repository.save(environment));
    }

    @Transactional(readOnly = true)
    public List<ApiEnvironmentResponse> getAll() {

        return repository.findAllByOwner_IdOrderByUpdatedAtDesc(
                        getCurrentUserId()
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApiEnvironmentResponse getById(UUID id) {

        return toResponse(findEnvironment(id));
    }

    @Transactional
    public ApiEnvironmentResponse update(
            UUID id,
            ApiEnvironmentRequest request) {

        ApiEnvironment environment = findEnvironment(id);

        applyRequest(environment, request);

        return toResponse(repository.save(environment));
    }

    @Transactional
    public void delete(UUID id) {

        repository.delete(findEnvironment(id));
    }

    private ApiEnvironment findEnvironment(UUID id) {

        return repository.findByIdAndOwner_Id(
                        id,
                        getCurrentUserId()
                )
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Environment not found: " + id
                ));
    }

    private void applyRequest(
            ApiEnvironment environment,
            ApiEnvironmentRequest request) {

        environment.setName(request.name().trim());

        try {
            environment.setVariablesJson(
                    objectMapper.writeValueAsString(
                            request.variables() == null
                                    ? Map.of()
                                    : request.variables()
                    )
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to serialize environment variables",
                    exception
            );
        }
    }

    private ApiEnvironmentResponse toResponse(
            ApiEnvironment environment) {

        Map<String, String> variables;

        try {
            variables = objectMapper.readValue(
                    environment.getVariablesJson(),
                    new TypeReference<Map<String, String>>() {}
            );
        } catch (Exception exception) {
            variables = Map.of();
        }

        return new ApiEnvironmentResponse(
                environment.getId(),
                environment.getName(),
                variables,
                environment.getCreatedAt(),
                environment.getUpdatedAt()
        );
    }
}
