
package com.tracenest.backend.controller;

import com.tracenest.backend.dto.NotificationResponse;
import com.tracenest.backend.dto.UnreadNotificationResponse;
import com.tracenest.backend.service.NotificationService;

import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService notificationService;

    public NotificationController(
            NotificationService notificationService) {

        this.notificationService = notificationService;
    }

    // Get latest 50 notifications
    @GetMapping
    public List<NotificationResponse> getNotifications() {
        return notificationService.getNotifications();
    }

    // Get unread count
    @GetMapping("/unread-count")
    public UnreadNotificationResponse getUnreadCount() {
        return notificationService.getUnreadCount();
    }

    // Mark one notification as read
    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markAsRead(
            @PathVariable UUID notificationId) {

        return notificationService.markAsRead(notificationId);
    }

    // Mark all notifications as read
    @PatchMapping("/read-all")
    public Map<String, Integer> markAllAsRead() {

        int updatedCount = notificationService.markAllAsRead();

        return Map.of("markedAsRead", updatedCount);
    }
}
