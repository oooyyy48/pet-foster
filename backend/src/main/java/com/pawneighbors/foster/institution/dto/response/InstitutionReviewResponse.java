package com.pawneighbors.foster.institution.dto.response;

import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.InstitutionReviewType;
import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record InstitutionReviewResponse(String id, String institutionId, int submissionNo, String submittedBy,
                                        Instant submittedAt, JsonNode profileSnapshot, InstitutionStatus status,
                                        String reviewerId, Instant reviewedAt, String reviewNote,
                                        List<Document> documents, InstitutionReviewType reviewType, JsonNode previousLocation) {
    public record Document(String fileId, String documentType, String downloadUrl) {
    }
}
