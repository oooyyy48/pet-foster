package com.pawneighbors.foster.account.entity;

import com.pawneighbors.foster.account.dto.response.PetResponse;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;

public record PetEntity(long id, String name, String species, String breed, BigDecimal weightKg,
                        LocalDate birthDate, String vaccinationNotes, String specialCareNotes,
                        LocalDateTime archivedAt, Long photoFileId) {
    public PetResponse toResponse() {
        return new PetResponse(Long.toString(id), name, species, breed, weightKg, birthDate,
                vaccinationNotes, specialCareNotes, archivedAt == null ? null : archivedAt.toInstant(ZoneOffset.UTC),
                photoFileId == null ? null : photoFileId.toString());
    }
}
