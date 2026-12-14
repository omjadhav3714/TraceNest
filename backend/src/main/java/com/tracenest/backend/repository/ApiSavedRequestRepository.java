
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.ApiSavedRequest;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiSavedRequestRepository
        extends JpaRepository<ApiSavedRequest, UUID> {

    List<ApiSavedRequest> findAllByOwner_IdOrderByUpdatedAtDesc(
            UUID ownerId
    );

    Optional<ApiSavedRequest> findByIdAndOwner_Id(
            UUID requestId,
            UUID ownerId
    );

    List<ApiSavedRequest>
    findAllByOwner_IdAndCollection_IdOrderByUpdatedAtDesc(
            UUID ownerId,
            UUID collectionId
    );

    List<ApiSavedRequest>
    findAllByOwner_IdAndCollectionIsNullOrderByUpdatedAtDesc(
            UUID ownerId
    );
}
