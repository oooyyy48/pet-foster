package com.pawneighbors.foster.institution.entity;

import com.pawneighbors.foster.institution.model.InstitutionStatus;
import java.math.BigDecimal;

public record InstitutionEntity(long id, long ownerAccountId, String name, String description, String cityCode,
                                String address, BigDecimal longitude, BigDecimal latitude, String coordinateSystem, String timeZone,
                                String contactName, String contactPhone, String openingHours,
                                InstitutionStatus status, BigDecimal ratingAvg, int ratingCount) {
}
