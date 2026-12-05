package com.pawneighbors.foster.community.dto;

import java.time.Instant;

public record ReviewResponse(String id, String orderId, String nickname, int stars, String content,
                             String reply, Instant repliedAt, Instant createdAt) {
}
