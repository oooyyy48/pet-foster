package com.pawneighbors.foster.community.dto;

import com.pawneighbors.foster.community.model.ComplaintStatus;
import java.time.Instant;
import java.util.List;

public record ComplaintResponse(String id, String orderId, String openedBy, String category, String description,
                                ComplaintStatus status, String closedBy, Instant closedAt, String resolution,
                                Instant createdAt) {
    public record Detail(ComplaintResponse complaint, List<Entry> history) {
    }

    public record Entry(String id, String actorAccountId, String type, String content,
                        ComplaintStatus fromStatus, ComplaintStatus toStatus, Instant createdAt) {
    }
}
