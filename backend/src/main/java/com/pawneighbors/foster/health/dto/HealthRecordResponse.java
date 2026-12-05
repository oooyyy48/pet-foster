package com.pawneighbors.foster.health.dto;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

public record HealthRecordResponse(String id, LocalDate recordDate, String appetiteStatus, String energyStatus,
                                   String stoolStatus, String note, boolean abnormal, Instant createdAt,
                                   List<Attachment> media) {
    public record Attachment(String id, String mimeType, String url) {
    }
}
