
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.ApiRequestCollection;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ApiRequestCollectionRepository
        extends JpaRepository<ApiRequestCollection, UUID> {

    List<ApiRequestCollection> findAllByOwner_IdOrderByUpdatedAtDesc(
            UUID ownerId
    );

    Optional<ApiRequestCollection> findByIdAndOwner_Id(
            UUID collectionId,
            UUID ownerId
    );

    boolean existsByIdAndOwner_Id(
            UUID collectionId,
            UUID ownerId
    );
}
