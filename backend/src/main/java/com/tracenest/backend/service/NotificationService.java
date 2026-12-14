
package com.tracenest.backend.service;

import com.tracenest.backend.dto.NotificationResponse;
import com.tracenest.backend.dto.UnreadNotificationResponse;
import com.tracenest.backend.entity.UserNotification;
import com.tracenest.backend.exception.ResourceNotFoundException;
import com.tracenest.backend.repository.UserNotificationRepository;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class NotificationService {

    private final UserNotificationRepository notificationRepository;

    public NotificationService(
            UserNotificationRepository notificationRepository) {

        this.notificationRepository = notificationRepository;
    }

    // Get latest 50 notifications

    @Transactional(readOnly = true)
    public List<NotificationResponse> getNotifications() {

        UUID userId = getCurrentUserId();

        return notificationRepository
                .findTop50ByRecipient_IdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    // Get unread notification count

    @Transactional(readOnly = true)
    public UnreadNotificationResponse getUnreadCount() {

        UUID userId = getCurrentUserId();

        long count =
                notificationRepository
                        .countByRecipient_IdAndReadAtIsNull(userId);

        return new UnreadNotificationResponse(count);
    }

    // Mark one notification as read

    @Transactional
    public NotificationResponse markAsRead(UUID notificationId) {

        UUID userId = getCurrentUserId();

        UserNotification notification =
                notificationRepository
                        .findByIdAndRecipient_Id(notificationId, userId)
                        .orElseThrow(() ->
                                new ResourceNotFoundException(
                                        "Notification not found"
                                ));

        if (notification.getReadAt() == null) {
            notification.setReadAt(LocalDateTime.now());
            notification = notificationRepository.save(notification);
        }

        return toResponse(notification);
    }

    // Mark all notifications as read

    @Transactional
    public int markAllAsRead() {

        UUID userId = getCurrentUserId();

        return notificationRepository.markAllAsRead(
                userId,
                LocalDateTime.now()
        );
    }

    private UUID getCurrentUserId() {

        String principal =
                SecurityContextHolder.getContext()
                        .getAuthentication()
                        .getName();

        return UUID.fromString(principal);
    }

    private NotificationResponse toResponse(
            UserNotification notification) {

        UUID incidentId = notification.getIncident() == null
                ? null
                : notification.getIncident().getId();

        return new NotificationResponse(
                notification.getId(),
                incidentId,
                notification.getType(),
                notification.getTitle(),
                notification.getMessage(),
                notification.getReadAt(),
                notification.getCreatedAt()
        );
    }
}
