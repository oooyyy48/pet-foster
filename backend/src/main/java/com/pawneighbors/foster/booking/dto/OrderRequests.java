package com.pawneighbors.foster.booking.dto;

import com.pawneighbors.foster.common.model.StayRange;
import com.pawneighbors.foster.common.web.RequestKeys;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

public final class OrderRequests {
    private OrderRequests() {
    }

    public record Quote(@NotNull @Positive Long serviceId, @NotNull @Positive Long petId,
                        @NotNull LocalDate checkIn, @NotNull LocalDate checkOut) {
        public StayRange range() {
            return new StayRange(checkIn, checkOut);
        }
    }

    public record Create(@NotNull @Positive Long serviceId, @NotNull @Positive Long petId,
                         @NotNull LocalDate checkIn, @NotNull LocalDate checkOut,
                         @NotBlank @Pattern(regexp = RequestKeys.FORMAT) String requestId,
                         @Pattern(regexp = "[0-9a-f]{64}") String quoteRevision, @Positive Long previousOrderId) {
        public Quote quote() {
            return new Quote(serviceId, petId, checkIn, checkOut);
        }
    }

    public record Reason(@Size(max = 1000) String reason) {
    }

    public record Rejection(@NotBlank @Size(max = 1000) String reason) {
    }
}
