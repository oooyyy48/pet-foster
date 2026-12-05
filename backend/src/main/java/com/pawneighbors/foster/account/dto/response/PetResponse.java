package com.pawneighbors.foster.account.dto.response;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

public record PetResponse(String id, String name, String species, String breed, BigDecimal weightKg,
                          LocalDate birthDate, String vaccinationNotes, String specialCareNotes, Instant archivedAt,
                          String photoFileId) {
}
