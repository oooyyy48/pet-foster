package com.pawneighbors.foster.institution.entity;

import com.pawneighbors.foster.institution.model.InstitutionStatus;
import com.pawneighbors.foster.institution.model.InstitutionReviewType;
import java.time.LocalDateTime;

public record InstitutionReviewEntity(long id, long institutionId, int submissionNo, long submittedBy,
                                      LocalDateTime submittedAt, String profileSnapshot, InstitutionStatus status,
                                      Long reviewerId, LocalDateTime reviewedAt, String reviewNote,
                                      InstitutionReviewType reviewType, String previousLocation) {
}
