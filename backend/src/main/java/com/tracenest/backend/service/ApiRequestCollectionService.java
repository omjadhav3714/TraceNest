
package com.tracenest.backend.service;

import com.tracenest.backend.dto.ApiRequestCollectionRequest;
import com.tracenest.backend.dto.ApiRequestCollectionResponse;
import com.tracenest.backend.entity.ApiRequestCollection;
import com.tracenest.backend.entity.UserAccount;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.ApiRequestCollectionRepository;
import com.tracenest.backend.repository.ApiSavedRequestRepository;
import com.tracenest.backend.repository.UserAccountRepository;

import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ApiRequestCollectionService {

    private final ApiRequestCollectionRepository repository;
    private final ApiSavedRequestRepository savedRequestRepository;
    private final UserAccountRepository userRepository;

    public ApiRequestCollectionService(
            ApiRequestCollectionRepository repository,
            ApiSavedRequestRepository savedRequestRepository,
            UserAccountRepository userRepository) {

        this.repository = repository;
        this.savedRequestRepository = savedRequestRepository;
        this.userRepository = userRepository;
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
    public ApiRequestCollectionResponse create(
            ApiRequestCollectionRequest request) {

        ApiRequestCollection collection = new ApiRequestCollection();

        collection.setOwner(getCurrentUser());
        applyRequest(collection, request);

        return toResponse(repository.save(collection));
    }

    @Transactional(readOnly = true)
    public List<ApiRequestCollectionResponse> getAll() {
        return repository
                .findAllByOwner_IdOrderByUpdatedAtDesc(getCurrentUserId())
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public ApiRequestCollectionResponse getById(UUID id) {
        return toResponse(findCollection(id));
    }

    @Transactional
    public ApiRequestCollectionResponse update(
            UUID id,
            ApiRequestCollectionRequest request) {

        ApiRequestCollection collection = findCollection(id);
        applyRequest(collection, request);

        return toResponse(repository.save(collection));
    }

    @Transactional
    public void delete(UUID id) {

        ApiRequestCollection collection = findCollection(id);

        var requests = savedRequestRepository
                .findAllByOwner_IdAndCollection_IdOrderByUpdatedAtDesc(
                        getCurrentUserId(),
                        id
                );

        requests.forEach(request -> request.setCollection(null));

        savedRequestRepository.saveAll(requests);
        repository.delete(collection);
    }

    private ApiRequestCollection findCollection(UUID id) {
        return repository.findByIdAndOwner_Id(id, getCurrentUserId())
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Collection not found: " + id));
    }

    private void applyRequest(
            ApiRequestCollection collection,
            ApiRequestCollectionRequest request) {

        collection.setName(request.name().trim());

        collection.setDescription(
                request.description() == null
                        ? null
                        : request.description().trim()
        );
    }

    private ApiRequestCollectionResponse toResponse(
            ApiRequestCollection collection) {

        return new ApiRequestCollectionResponse(
                collection.getId(),
                collection.getName(),
                collection.getDescription(),
                collection.getCreatedAt(),
                collection.getUpdatedAt()
        );
    }
}
