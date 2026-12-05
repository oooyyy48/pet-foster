package com.pawneighbors.foster.health.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import java.util.List;

public record HealthRecordRequest(@NotNull LocalDate recordDate,
                                  @NotBlank @Size(max = 32) String appetiteStatus,
                                  @NotBlank @Size(max = 32) String energyStatus,
                                  @NotBlank @Size(max = 32) String stoolStatus,
                                  @Size(max = 2000) String note, @NotNull Boolean abnormal,
                                  @Size(max = 100) List<@NotNull @Positive Long> fileIds) {
}
