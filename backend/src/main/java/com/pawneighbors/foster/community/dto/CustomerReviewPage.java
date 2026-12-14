package com.pawneighbors.foster.community.dto;

import com.pawneighbors.foster.community.model.ReviewStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record CustomerReviewPage(List<Stay> items, long total, long page, long pageSize, Counts counts) {
    public enum Filter { ALL, PENDING, REVIEWED, REPLIED }

    public record Counts(long all, long pending, long reviewed, long replied) {
        public long totalFor(Filter filter) {
            return switch (filter) {
                case ALL -> all;
                case PENDING -> pending;
                case REVIEWED -> reviewed;
                case REPLIED -> replied;
            };
        }
    }

    public record Stay(String orderId, String institutionName, String petName, String species, String serviceName,
                       LocalDate checkInDate, LocalDate checkOutDate, int nights, Feedback review) {}

    public record Feedback(int stars, String content, Instant createdAt, String reply, Instant repliedAt,
                           ReviewStatus status, String hiddenReason) {}
}
