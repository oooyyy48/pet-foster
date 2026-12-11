package com.pawneighbors.foster.booking.dto;

import com.pawneighbors.foster.account.dto.response.PetResponse;
import com.pawneighbors.foster.booking.entity.FosterOrder;
import com.pawneighbors.foster.booking.entity.OrderHistory;
import com.pawneighbors.foster.booking.model.OrderStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import tools.jackson.databind.JsonNode;

public final class OrderResponses {
    private OrderResponses() {
    }

    public record Quote(String institutionId, String serviceId, String petId, String serviceName, LocalDate checkIn,
                        LocalDate checkOut, String timeZone, int nights, int petCount, String nightlyPrice,
                        String totalAmount, String currency, JsonNode cancellationRule, String quoteRevision) {
    }

    public record Summary(String id, String orderNo, String customerAccountId, String institutionId, String serviceId,
                          String petId, String serviceName, LocalDate checkIn, LocalDate checkOut, String timeZone,
                          int nights, int petCount, String nightlyPrice, String totalAmount, OrderStatus status,
                          Instant payDeadlineAt, Instant paidAt, Instant checkedInAt, Instant checkedOutAt, Instant createdAt,
                          String petName, String institutionName, String customerName, Instant confirmationDeadlineAt,
                          String previousOrderId, String petPhotoFileId) {
        public static Summary from(FosterOrder order) {
            return from(order, null, null);
        }

        public static Summary from(FosterOrder order, String petName, String institutionName) {
            return from(order, petName, institutionName, null, null, null, null);
        }

        public static Summary from(FosterOrder order, String petName, String institutionName, String customerName,
                                   LocalDateTime confirmationDeadlineAt, Long previousOrderId, Long petPhotoFileId) {
            return new Summary(Long.toString(order.id()), order.orderNo(), Long.toString(order.customerAccountId()),
                    Long.toString(order.institutionId()), Long.toString(order.serviceId()), Long.toString(order.petId()),
                    order.serviceNameSnapshot(), order.checkInDate(), order.checkOutDate(), order.stayTimeZone(),
                    order.nights(), order.petCount(), order.nightlyPriceSnapshot().toPlainString(),
                    order.totalAmount().toPlainString(), order.status(), utc(order.payDeadlineAt()), utc(order.paidAt()),
                    utc(order.checkedInAt()), utc(order.checkedOutAt()), utc(order.createdAt()),
                    petName, institutionName, customerName, utc(confirmationDeadlineAt),
                    previousOrderId == null ? null : previousOrderId.toString(),
                    petPhotoFileId == null ? null : petPhotoFileId.toString());
        }
    }

    public record Detail(Summary order, PetResponse pet, JsonNode cancellationRule, List<TimelineEntry> timeline,
                         JsonNode careSnapshot) {
    }

    /** Explicit projection: new fields on the manager/customer DTO cannot leak to employees. */
    public record StaffSummary(String id, String orderNo, String institutionId, String serviceId, String petId,
                               String serviceName, LocalDate checkIn, LocalDate checkOut, String timeZone,
                               int nights, int petCount, OrderStatus status, Instant payDeadlineAt, Instant paidAt,
                               Instant checkedInAt, Instant checkedOutAt, Instant createdAt, String petName,
                               String institutionName, String customerName, Instant confirmationDeadlineAt,
                               String previousOrderId, String petPhotoFileId) {
        public static StaffSummary from(Summary order) {
            return new StaffSummary(order.id(), order.orderNo(), order.institutionId(), order.serviceId(), order.petId(),
                    order.serviceName(), order.checkIn(), order.checkOut(), order.timeZone(), order.nights(),
                    order.petCount(), order.status(), order.payDeadlineAt(), order.paidAt(), order.checkedInAt(),
                    order.checkedOutAt(), order.createdAt(), order.petName(), order.institutionName(),
                    order.customerName(), order.confirmationDeadlineAt(), order.previousOrderId(), order.petPhotoFileId());
        }
    }

    public record StaffTimeline(OrderStatus fromStatus, OrderStatus toStatus, String actorType, String actorAccountId,
                                String reasonCode, Instant createdAt) {
        static StaffTimeline from(TimelineEntry event) {
            return new StaffTimeline(event.fromStatus(), event.toStatus(), event.actorType(), event.actorAccountId(),
                    event.reasonCode(), event.createdAt());
        }
    }

    public record StaffCare(String petName, String specialCareNotes, String vaccinationNotes) {
        static StaffCare from(JsonNode care) {
            return care == null ? null : new StaffCare(text(care, "petName"), text(care, "specialCareNotes"),
                    text(care, "vaccinationNotes"));
        }

        private static String text(JsonNode care, String key) {
            var field = care.path(key);
            return field.isTextual() ? field.asText() : null;
        }
    }

    public record StaffDetail(StaffSummary order, PetResponse pet, List<StaffTimeline> timeline, StaffCare careSnapshot) {
        public static StaffDetail from(Detail detail) {
            return new StaffDetail(StaffSummary.from(detail.order()), detail.pet(),
                    detail.timeline().stream().map(StaffTimeline::from).toList(), StaffCare.from(detail.careSnapshot()));
        }
    }

    public record TimelineEntry(OrderStatus fromStatus, OrderStatus toStatus, String actorType, String actorAccountId,
                                String reasonCode, String reason, Instant createdAt) {
        public static TimelineEntry from(OrderHistory row) {
            return new TimelineEntry(row.fromStatus(), row.toStatus(), row.actorType(),
                    row.actorAccountId() == null ? null : row.actorAccountId().toString(),
                    row.reasonCode(), row.reasonText(), utc(row.createdAt()));
        }
    }

    private static Instant utc(LocalDateTime time) {
        return time == null ? null : time.toInstant(ZoneOffset.UTC);
    }
}
