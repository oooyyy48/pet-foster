package com.pawneighbors.foster.notification.dto;

import java.time.Instant;

public record NotificationResponse(String id, String category, String title, String content, String resourceType,
                                   String resourceId, Instant readAt, Instant createdAt) {
}
