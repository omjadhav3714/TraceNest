
package com.tracenest.backend.repository;

import com.tracenest.backend.entity.UserNotification;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface UserNotificationRepository
        extends JpaRepository<UserNotification, UUID> {

    List<UserNotification>
    findTop50ByRecipient_IdOrderByCreatedAtDesc(UUID userId);

    Optional<UserNotification>
    findByIdAndRecipient_Id(UUID notificationId, UUID userId);

    long countByRecipient_IdAndReadAtIsNull(UUID userId);

    long countByRecipient_Id(UUID userId);

    @Modifying
    @Query("""
        UPDATE UserNotification n
        SET n.readAt = :readAt
        WHERE n.recipient.id = :userId
        AND n.readAt IS NULL
    """)
    int markAllAsRead(
            @Param("userId") UUID userId,
            @Param("readAt") LocalDateTime readAt
    );
}
