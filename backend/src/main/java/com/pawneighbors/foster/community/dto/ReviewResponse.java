package com.pawneighbors.foster.community.dto;

import com.pawneighbors.foster.community.model.ReviewReportStatus;
import com.pawneighbors.foster.community.model.ReviewStatus;
import java.time.Instant;

public record ReviewResponse(String id, String orderId, String nickname, int stars, String content,
                             String reply, Instant repliedAt, Instant createdAt, ReviewStatus status,
                             String hiddenReason, ReviewReportStatus reportStatus) {
}
