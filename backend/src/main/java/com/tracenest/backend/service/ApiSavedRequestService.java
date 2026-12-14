
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiSavedRequestRequest;
import com.tracenest.backend.dto.ApiSavedRequestResponse;
import com.tracenest.backend.entity.ApiRequestCollection;
import com.tracenest.backend.entity.ApiSavedRequest;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiRequestCollectionRepository;
import com.tracenest.backend.repository.ApiSavedRequestRepository;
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
public class ApiSavedRequestService {

    private final ApiSavedRequestRepository repository;
    private final ApiRequestCollectionRepository collectionRepository;
    private final UserAccountRepository userRepository;
    private final ObjectMapper objectMapper;

    public ApiSavedRequestService(
            ApiSavedRequestRepository repository,
            ApiRequestCollectionRepository collectionRepository,
            UserAccountRepository userRepository,
            ObjectMapper objectMapper) {

        this.repository = repository;
        this.collectionRepository = collectionRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    private UUID getCurrentUserId() {
        return UUID.fromString(
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName()
        );
    }

    private UserAccount getCurrentUser() {
        return userRepository.findById(getCurrentUserId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));
    }

    @Transactional
    public ApiSavedRequestResponse create(ApiSavedRequestRequest request) {

        ApiSavedRequest savedRequest = new ApiSavedRequest();

        savedRequest.setOwner(getCurrentUser());
        applyRequest(savedRequest, request);

        return toResponse(repository.save(savedRequest));
    }

    @Transactional(readOnly = true)
    public List<ApiSavedRequestResponse> getAll() {

        return repository
                .findAllByOwner_IdOrderByUpdatedAtDesc(getCurrentUserId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApiSavedRequestResponse getById(UUID id) {
        return toResponse(findRequest(id));
    }

    @Transactional
    public ApiSavedRequestResponse update(
            UUID id,
            ApiSavedRequestRequest request) {

        ApiSavedRequest savedRequest = findRequest(id);
        applyRequest(savedRequest, request);

        return toResponse(repository.save(savedRequest));
    }

    @Transactional
    public ApiSavedRequestResponse addToCollection(
            UUID requestId,
            UUID collectionId) {

        ApiSavedRequest savedRequest = findRequest(requestId);

        ApiRequestCollection collection =
                collectionRepository.findByIdAndOwner_Id(
                        collectionId,
                        getCurrentUserId()
                ).orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Collection not found: " + collectionId
                        ));

        savedRequest.setCollection(collection);

        return toResponse(repository.save(savedRequest));
    }

    @Transactional
    public ApiSavedRequestResponse removeFromCollection(UUID requestId) {

        ApiSavedRequest savedRequest = findRequest(requestId);
        savedRequest.setCollection(null);

        return toResponse(repository.save(savedRequest));
    }

    @Transactional(readOnly = true)
    public List<ApiSavedRequestResponse> getByCollection(UUID collectionId) {

        collectionRepository.findByIdAndOwner_Id(
                collectionId,
                getCurrentUserId()
        ).orElseThrow(() ->
                new ResourceNotFoundException(
                        "Collection not found: " + collectionId
                ));

        return repository
                .findAllByOwner_IdAndCollection_IdOrderByUpdatedAtDesc(
                        getCurrentUserId(),
                        collectionId
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ApiSavedRequestResponse> getUnorganized() {

        return repository
                .findAllByOwner_IdAndCollectionIsNullOrderByUpdatedAtDesc(
                        getCurrentUserId()
                )
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public void delete(UUID id) {
        repository.delete(findRequest(id));
    }

    private ApiSavedRequest findRequest(UUID id) {

        return repository.findByIdAndOwner_Id(
                id,
                getCurrentUserId()
        ).orElseThrow(() ->
                new ResourceNotFoundException(
                        "Saved request not found: " + id
                ));
    }

    private void applyRequest(
            ApiSavedRequest savedRequest,
            ApiSavedRequestRequest request) {

        savedRequest.setName(request.name().trim());
        savedRequest.setUrl(request.url().trim());
        savedRequest.setMethod(request.method().toUpperCase());

        try {
            savedRequest.setHeadersJson(
                    objectMapper.writeValueAsString(
                            request.headers() == null
                                    ? Map.of()
                                    : request.headers()
                    )
            );
        } catch (Exception exception) {
            throw new IllegalStateException(
                    "Unable to serialize request headers", exception);
        }

        savedRequest.setBody(request.body());
    }

    private ApiSavedRequestResponse toResponse(
            ApiSavedRequest savedRequest) {

        Map<String, String> headers;

        try {
            headers = objectMapper.readValue(
                    savedRequest.getHeadersJson(),
                    new TypeReference<Map<String, String>>() {}
            );
        } catch (Exception exception) {
            headers = Map.of();
        }

        ApiRequestCollection collection = savedRequest.getCollection();

        return new ApiSavedRequestResponse(
                savedRequest.getId(),
                savedRequest.getName(),
                savedRequest.getUrl(),
                savedRequest.getMethod(),
                headers,
                savedRequest.getBody(),
                collection == null ? null : collection.getId(),
                collection == null ? null : collection.getName(),
                savedRequest.getCreatedAt(),
                savedRequest.getUpdatedAt()
        );
    }
}
