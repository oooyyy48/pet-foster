package com.pawneighbors.foster.reporting.dto;

import com.pawneighbors.foster.booking.dto.OrderResponses;
import com.pawneighbors.foster.booking.model.OrderException;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.reporting.model.FulfillmentQueue;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

public final class ReportResponses {
    private ReportResponses() {
    }

    public record Metrics(long createdOrders, long completedOrders, long payments, long refunds,
                          String paidAmount, String refundedAmount, String netAmount, String topupAmount) {
    }

    public record Day(LocalDate date, Metrics metrics) {
    }

    public record Report(LocalDate from, LocalDate to, String timeZone, Instant generatedAt,
                         String currency, String accountingBasis, Metrics totals, List<Day> days,
                         InstitutionOption institution, Comparison comparison) {
        public Report(LocalDate from, LocalDate to, String timeZone, Instant generatedAt, String currency,
                      String accountingBasis, Metrics totals, List<Day> days) {
            this(from, to, timeZone, generatedAt, currency, accountingBasis, totals, days, null, null);
        }
    }

    public record InstitutionOption(String id, String name) {
    }

    public record Comparison(LocalDate currentFrom, LocalDate currentTo, LocalDate previousFrom, LocalDate previousTo,
                             Metrics currentTotals, Metrics previousTotals, List<Day> previousDays) {
    }

    public record ReportEvent(String id, String orderId, String orderNo, String serviceName, Instant occurredAt, String amount) {
    }

    public record PlatformOverview(long customers, long institutionAccounts, long administrators,
                                   long disabledAccounts, long approvedInstitutions, long pendingInstitutions,
                                   long rejectedInstitutions, long pendingRefunds, long openComplaints) {
    }

    public record PlatformDashboard(PlatformOverview overview, Report report) {
    }

    public record PlatformSnapshot(PlatformOverview overview, Instant generatedAt, String timeZone,
                                   PlatformTodos todos, Map<OrderException, Long> orderExceptions) {
    }

    public record PlatformTodos(List<TodoItem> institutionReviews, List<TodoItem> refunds, List<TodoItem> complaints) {
    }

    public record TodoItem(String id, String label, String status, Instant queuedAt, long waitSeconds) {
    }

    public record Workload(long awaitingConfirmation, long awaitingPayment, long checkIns, long checkOuts) {
    }

    public record InstitutionDashboard(LocalDate today, Workload workload,
                                       List<OrderResponses.Summary> nextOrders, Report report) {
    }

    public record FulfillmentCounts(long checkIns, long dailyRecords, long checkOuts,
                                    long awaitingConfirmation, long awaitingPayment, long overdueCheckOuts) {
    }

    public record FulfillmentItem(String id, String orderNo, String petName, String serviceName,
                                  LocalDate checkIn, LocalDate checkOut, Instant confirmationDeadlineAt) {
    }

    public record InstitutionFulfillment(LocalDate today, String timeZone, Instant generatedAt, FulfillmentCounts counts,
                                         FulfillmentQueue queue, PageResult<FulfillmentItem> orders) {
    }

    public record Customer(String id, String nickname, String phone, long orders, Instant lastOrderAt,
                           Instant firstOrderAt, long activeOrders, long pendingOrders, long inCareOrders,
                           long completedOrders, String completedAmount, List<String> pets) {
    }

    public record CustomerSummary(long customers, long followUp, long active, long returning, long inCare) {
    }
}
