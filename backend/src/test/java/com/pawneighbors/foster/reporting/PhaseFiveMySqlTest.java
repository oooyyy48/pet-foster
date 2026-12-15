package com.pawneighbors.foster.reporting;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "foster.jwt.secret=phase-five-for-integration-tests-only",
        "foster.demo-topup-enabled=true", "foster.booking.timeout-job-enabled=false",
        "foster.notification.delivery-enabled=false", "foster.media.cleanup-enabled=false",
        "foster.platform-time-zone=Asia/Shanghai"
})
class PhaseFiveMySqlTest {
    private static final String ADMIN = phone();
    private static final String PASSWORD = "phase-five-only-test-password";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN);
        registry.add("foster.bootstrap.admin-password", () -> PASSWORD);
    }

    @Test
    void fulfillmentQueuesUseLocalDateAndOrderStateAndDoNotLeakAcrossInstitutions() {
        var zone = java.time.ZoneOffset.UTC;
        var utcToday = LocalDate.now(zone);
        String localZone = LocalDate.now(ZoneId.of("Pacific/Kiritimati")).equals(utcToday)
                ? "Pacific/Honolulu" : "Pacific/Kiritimati";
        var shop = institution(localZone);
        var other = institution(localZone);
        var owner = shop.owner().token();
        var customer = customer();
        var today = LocalDate.now(ZoneId.of(localZone));
        var first = fulfillmentOrder(shop, customer, today, today.plusDays(2), "CONFIRMED");
        for (int i = 0; i < 10; i++) fulfillmentOrder(shop, customer, today, today.plusDays(1), "CONFIRMED");
        fulfillmentOrder(shop, customer, today.minusDays(1), today.plusDays(1), "CONFIRMED");
        fulfillmentOrder(shop, customer, today.plusDays(1), today.plusDays(2), "CONFIRMED");
        var late = fulfillmentOrder(shop, customer, today.minusDays(3), today.minusDays(1), "CHECKED_IN");
        var due = fulfillmentOrder(shop, customer, today.minusDays(2), today, "CHECKED_IN");
        var waitingRefund = fulfillmentOrder(shop, customer, today.minusDays(2), today, "REFUND_PENDING");
        var recorded = fulfillmentOrder(shop, customer, today.minusDays(1), today.plusDays(1), "CHECKED_IN");
        var healthRecord = Map.of("recordDate", today.toString(), "appetiteStatus", "正常",
                "energyStatus", "正常", "stoolStatus", "正常", "abnormal", false);
        ok("POST", "/institution/orders/" + recorded + "/health-records", owner,
                healthRecord, 201);
        fulfillmentOrder(other, customer, today, today.plusDays(1), "CONFIRMED");
        var laterAcceptance = fulfillmentOrder(shop, customer, today, today.plusDays(1), "PENDING_CONFIRMATION");
        var earlierAcceptance = fulfillmentOrder(shop, customer, today, today.plusDays(1), "PENDING_CONFIRMATION");
        fulfillmentOrder(other, customer, today, today.plusDays(1), "PENDING_CONFIRMATION");
        db.update("UPDATE foster_order SET confirmation_deadline_at=UTC_TIMESTAMP(3)+INTERVAL 20 MINUTE WHERE id=?", laterAcceptance);
        db.update("UPDATE foster_order SET confirmation_deadline_at=UTC_TIMESTAMP(3)+INTERVAL 10 MINUTE WHERE id=?", earlierAcceptance);

        String base = "/institution/dashboard/fulfillment";
        var checkIns = ok("GET", base, owner, null, 200);
        assertThat(checkIns.path("today").asString()).isEqualTo(today.toString());
        assertThat(checkIns.path("timeZone").asString()).isEqualTo(localZone);
        assertThat(checkIns.path("counts").path("checkIns").asInt()).isEqualTo(11);
        assertThat(checkIns.path("counts").path("overdueCheckOuts").asInt()).isEqualTo(1);
        var accept = ok("GET", base + "?queue=ACCEPT", owner, null, 200).path("orders");
        assertThat(accept.path("items").valueStream().map(item -> item.path("id").asLong()).toList())
                .containsExactly(earlierAcceptance, laterAcceptance);
        assertThat(accept.path("items").get(0).path("confirmationDeadlineAt").asString()).endsWith("Z");
        assertThat(checkIns.path("orders").path("items").size()).isEqualTo(10);
        assertThat(checkIns.path("orders").path("items").get(0).path("id").asString()).isEqualTo(Long.toString(first));
        assertThat(checkIns.path("orders").path("items").get(0).path("petName").asString()).isEqualTo("团团");
        var next = ok("GET", base + "?page=2", owner, null, 200).path("orders");
        assertThat(next.path("items").size()).isEqualTo(1);
        assertThat(next.path("total").asInt()).isEqualTo(11);
        var checkout = ok("GET", base + "?queue=CHECK_OUT", owner, null, 200).path("orders");
        assertThat(checkout.path("items").valueStream().map(item -> item.path("id").asLong()).toList())
                .containsExactly(late, due);
        var daily = ok("GET", base + "?queue=DAILY_RECORD", owner, null, 200).path("orders");
        var dailyIds = daily.path("items").valueStream().map(item -> item.path("id").asLong()).toList();
        assertThat(dailyIds).containsExactlyInAnyOrder(late, due, waitingRefund);
        assertThat(dailyIds.getFirst()).isEqualTo(late);
        ok("POST", "/institution/orders/" + late + "/health-records", owner,
                healthRecord, 201);
        assertThat(ok("GET", base + "?queue=DAILY_RECORD", owner, null, 200).path("orders").path("total").asInt()).isEqualTo(2);
        assertThat(ok("GET", base, other.owner().token(), null, 200).path("orders").path("total").asInt()).isEqualTo(1);
        ok("GET", base, customer.identity().token(), null, 403);
        ok("GET", base + "?page=0", owner, null, 400);
        ok("GET", base + "?queue=INVALID", owner, null, 400);
        db.update("UPDATE institution SET status='PENDING' WHERE id=?", other.id());
        ok("GET", base, other.owner().token(), null, 403);
    }

    @Test
    void alignsCrossMidnightReportsExportsAndInstitutionCustomerScope() {
        var a = institution("Asia/Shanghai");
        var b = institution("America/Los_Angeles");
        var customer = customer();
        var other = customer();
        String admin = login(ADMIN);
        var query = "?from=2020-03-07&to=2020-03-09";
        var baseline = ok("GET", "/admin/dashboard" + query, admin, null, 200).path("report");
        long orderA = historicalOrder(a, customer, "COMPLETED", "2020-03-07 15:59:59.500", "2020-03-07 15:59:59.500",
                "2020-03-09 15:59:59.999");
        long orderB = historicalOrder(b, other, "REFUNDED", "2020-03-07 16:00:00", "2020-03-07 16:00:00", null);
        postLedger(customer, orderA, null, "ORDER_PAYMENT", 60, "2020-03-07 15:59:59.500");
        postLedger(other, orderB, null, "ORDER_PAYMENT", 60, "2020-03-07 16:00:00");
        postLedger(other, orderB, refundRow(orderB, other), "ORDER_REFUND", 30, "2020-03-08 16:00:00");
        postLedger(customer, null, null, "DEMO_TOPUP", 100, "2020-03-07 15:00:00");

        String reportPath = "/institution/reports/orders";
        var reportA = ok("GET", reportPath + query, a.owner().token(), null, 200);
        var first = reportA.path("days").get(0).path("metrics");
        assertThat(first.path("paidAmount").asString()).isEqualTo("60.00");
        assertThat(first.path("createdOrders").asInt()).isEqualTo(1);
        assertThat(reportA.path("days").get(2).path("metrics").path("completedOrders").asInt()).isEqualTo(1);
        assertThat(reportA.path("totals").path("topupAmount").asString()).isEqualTo("0.00");
        var reportB = ok("GET", reportPath + query, b.owner().token(), null, 200);
        assertThat(reportB.path("timeZone").asString()).isEqualTo("America/Los_Angeles");
        assertThat(reportB.path("days").get(0).path("metrics").path("paidAmount").asString()).isEqualTo("60.00");
        assertThat(reportB.path("days").get(1).path("metrics").path("netAmount").asString()).isEqualTo("-30.00");
        assertThat(reportB.path("totals").path("completedOrders").asInt()).isZero();

        var csv = request("GET", reportPath + "/export" + query, b.owner().token(), null);
        assertThat(csv.statusCode()).isEqualTo(200);
        assertThat(csv.headers().firstValue("Content-Type").orElseThrow()).startsWith("text/csv");
        assertThat(csv.headers().firstValue("Content-Disposition").orElseThrow()).contains("orders-2020-03-07-2020-03-09.csv");
        assertThat(csv.body()).contains("2020-03-08", "America/Los_Angeles", "SIMULATED_WALLET", ",0.00,30.00,-30.00,0.00");
        ok("GET", reportPath + "?from=2020-03-07", a.owner().token(), null, 400);

        var platform = ok("GET", "/admin/dashboard" + query, admin, null, 200);
        var platformReport = platform.path("report");
        assertDelta(platformReport.path("totals"), baseline.path("totals"), "netAmount", "90.00");
        assertDelta(platformReport.path("totals"), baseline.path("totals"), "topupAmount", "100.00");
        assertDelta(platformReport.path("days").get(2).path("metrics"), baseline.path("days").get(2).path("metrics"),
                "refundedAmount", "30.00");
        assertThat(platform.path("overview").path("administrators").asInt()).isPositive();
        ok("GET", "/admin/dashboard", a.owner().token(), null, 403);
        var snapshot = ok("GET", "/admin/dashboard/overview", admin, null, 200);
        assertThat(snapshot.path("overview")).isEqualTo(platform.path("overview"));
        assertThat(snapshot.path("timeZone").asString()).isEqualTo("Asia/Shanghai");
        assertThat(snapshot.path("generatedAt").asString()).isNotBlank();
        var independentReport = ok("GET", "/admin/dashboard/report" + query, admin, null, 200);
        assertThat(independentReport.path("totals")).isEqualTo(platformReport.path("totals"));
        assertThat(independentReport.path("days")).isEqualTo(platformReport.path("days"));
        var recent = ok("GET", "/admin/dashboard/report?days=30", admin, null, 200);
        assertThat(recent.path("days").size()).isEqualTo(30);
        assertThat(LocalDate.parse(recent.path("from").asString()).plusDays(29).toString())
                .isEqualTo(recent.path("to").asString());
        ok("GET", "/admin/dashboard/report" + query + "&days=30", admin, null, 400);
        ok("GET", "/admin/dashboard/report?days=31", admin, null, 400);
        ok("GET", "/admin/dashboard/overview", a.owner().token(), null, 403);
        ok("GET", "/admin/dashboard/report", a.owner().token(), null, 403);

        var reportBase = "/admin/dashboard/report";
        var scope = "&institutionId=" + a.id();
        long previousOrder = historicalOrder(a, customer, "CANCELLED", "2020-03-06 12:00:00", null, null);
        var filtered = ok("GET", reportBase + query + scope + "&compare=true", admin, null, 200);
        assertThat(filtered.path("institution").path("id").asLong()).isEqualTo(a.id());
        assertThat(filtered.path("timeZone").asString()).isEqualTo("Asia/Shanghai");
        assertThat(filtered.path("totals").path("createdOrders").asInt()).isEqualTo(1);
        assertThat(filtered.path("totals").path("topupAmount").asString()).isEqualTo("0.00");
        var comparison = filtered.path("comparison");
        assertThat(comparison.path("currentFrom").asString()).isEqualTo("2020-03-07");
        assertThat(comparison.path("currentTo").asString()).isEqualTo("2020-03-09");
        assertThat(comparison.path("previousFrom").asString()).isEqualTo("2020-03-04");
        assertThat(comparison.path("previousTo").asString()).isEqualTo("2020-03-06");
        assertThat(comparison.path("previousTotals").path("createdOrders").asInt()).isEqualTo(1);
        var currentDays = ok("GET", reportBase + "?days=7&compare=true", admin, null, 200);
        assertThat(currentDays.path("days").size()).isEqualTo(7);
        assertThat(currentDays.path("comparison").path("previousDays").size()).isEqualTo(6);
        assertThat(currentDays.path("comparison").path("currentTo").asString())
                .isEqualTo(LocalDate.parse(currentDays.path("to").asString()).minusDays(1).toString());
        assertThat(ok("GET", reportBase + "/institutions?keyword=" + a.id(), admin, null, 200).valueStream()
                .anyMatch(item -> item.path("id").asLong() == a.id())).isTrue();
        ok("GET", reportBase + "/institutions", a.owner().token(), null, 403);
        ok("GET", reportBase + query + "&institutionId=9223372036854775807", admin, null, 404);

        var eventPath = reportBase + "/events?";
        var completed = ok("GET", eventPath + "date=2020-03-09&metric=COMPLETED" + scope, admin, null, 200);
        assertThat(completed.path("total").asInt()).isEqualTo(filtered.path("totals").path("completedOrders").asInt());
        assertThat(completed.path("items").get(0).path("orderId").asLong()).isEqualTo(orderA);
        assertThat(completed.path("items").get(0).path("occurredAt").asString()).isEqualTo("2020-03-09T15:59:59.999Z");
        assertThat(ok("GET", eventPath + "date=2020-03-07&metric=COMPLETED" + scope, admin, null, 200).path("total").asInt()).isZero();
        assertThat(ok("GET", eventPath + "date=2020-03-06&metric=CREATED" + scope, admin, null, 200)
                .path("items").get(0).path("orderId").asLong()).isEqualTo(previousOrder);
        var paid = ok("GET", eventPath + "date=2020-03-08&metric=PAYMENT&institutionId=" + b.id(), admin, null, 200);
        assertThat(paid.path("total").asInt()).isEqualTo(1);
        assertThat(paid.path("items").get(0).path("occurredAt").asString()).isEqualTo("2020-03-07T16:00:00Z");
        var refunded = ok("GET", eventPath + "date=2020-03-09&metric=REFUND&institutionId=" + b.id(), admin, null, 200);
        assertThat(refunded.path("items").get(0).path("amount").asString()).isEqualTo("30.00");
        ok("GET", eventPath + "date=2020-03-09&metric=REFUND", a.owner().token(), null, 403);

        var exportPath = reportBase + "/export" + query + scope + "&compare=true";
        ok("GET", exportPath, admin, null, 403);
        ok("GET", exportPath, a.owner().token(), null, 403);
        long ownerId = ok("GET", "/me", admin, null, 200).path("id").asLong();
        db.update("INSERT INTO site_owner (id,account_id) VALUES (1,?)", ownerId);
        try {
            var exported = request("GET", exportPath, admin, null);
            assertThat(exported.statusCode()).isEqualTo(200);
            assertThat(exported.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
            assertThat(exported.body()).contains("CURRENT,true,\"2020-03-07\"", "PREVIOUS,true,\"2020-03-06\"", "SIMULATED_WALLET");
            assertThat(exported.body().lines()).hasSize(7);
            assertThat(exported.body()).contains(",1,0,1,0,60.00,0.00,60.00,\r\n");
            var pinned = request("GET", exportPath + "&comparisonThrough=2020-03-08", admin, null);
            assertThat(pinned.statusCode()).isEqualTo(200);
            assertThat(pinned.body().lines()).hasSize(6);
            assertThat(pinned.body()).contains("CURRENT,false,\"2020-03-09\"");
            ok("GET", exportPath + "&comparisonThrough=2020-03-10", admin, null, 400);
        } finally {
            db.update("DELETE FROM site_owner WHERE account_id=?", ownerId);
        }

        var workload = ok("GET", "/institution/dashboard" + query, a.owner().token(), null, 200);
        assertThat(workload.path("today").asString()).isEqualTo(LocalDate.now(SHANGHAI).toString());
        assertThat(workload.path("report").path("totals")).isEqualTo(reportA.path("totals"));
        var customers = ok("GET", "/institution/customers", a.owner().token(), null, 200);
        assertThat(customers.path("total").asInt()).isEqualTo(1);
        assertThat(customers.path("items").get(0).path("id").asLong()).isEqualTo(customer.identity().id());
        var profile = customers.path("items").get(0);
        assertThat(profile.path("orders").asInt()).isEqualTo(2);
        assertThat(profile.path("completedOrders").asInt()).isEqualTo(1);
        assertThat(profile.path("activeOrders").asInt()).isZero();
        assertThat(profile.path("completedAmount").asString()).isEqualTo("60.00");
        assertThat(profile.path("firstOrderAt").asString()).isEqualTo("2020-03-06T12:00:00Z");
        assertThat(profile.path("pets").size()).isEqualTo(1);
        var customerSummary = ok("GET", "/institution/customers/summary", a.owner().token(), null, 200);
        assertThat(customerSummary.path("customers").asInt()).isEqualTo(1);
        assertThat(customerSummary.path("returning").asInt()).isEqualTo(1);
        assertThat(customerSummary.path("active").asInt()).isZero();
        assertThat(ok("GET", "/institution/customers?segment=RETURNING&keyword=" + customer.identity().phone(),
                a.owner().token(), null, 200).path("total").asInt()).isEqualTo(1);
        assertThat(ok("GET", "/institution/customers?segment=ACTIVE", a.owner().token(), null, 200).path("total").asInt()).isZero();
        assertThat(ok("GET", "/institution/customers?keyword=nobody-here", a.owner().token(), null, 200).path("total").asInt()).isZero();
        ok("GET", "/institution/customers?segment=VIP", a.owner().token(), null, 400);
        var history = ok("GET", "/institution/customers/" + customer.identity().id() + "/orders", a.owner().token(), null, 200);
        assertThat(history.path("items").get(0).path("id").asLong()).isEqualTo(orderA);
        assertThat(history.path("items").get(0).path("petName").isNull()).isFalse();
        ok("GET", "/institution/customers/" + other.identity().id(), a.owner().token(), null, 404);
        ok("GET", "/institution/customers/" + other.identity().id() + "/orders", a.owner().token(), null, 404);
    }

    @Test
    void editsSettingsWithVersionsAndKeepsExistingOrderSnapshots() {
        var shop = institution("Asia/Shanghai");
        var customer = customer();
        String admin = login(ADMIN);
        var original = Map.of("ORDER_PAYMENT_TIMEOUT_MINUTES", savedSetting("ORDER_PAYMENT_TIMEOUT_MINUTES"),
                "DEFAULT_CANCELLATION_RULE", savedSetting("DEFAULT_CANCELLATION_RULE"));
        try {
            long firstOrder = createOrder(shop, customer, LocalDate.now(SHANGHAI));
            var originalOrder = ok("POST", "/institution/orders/" + firstOrder + "/accept", shop.owner().token(), null, 200);
            var previousRule = order(admin, firstOrder).path("cancellationRule");
            var timeoutPath = "/admin/settings/ORDER_PAYMENT_TIMEOUT_MINUTES";
            var timeout = original.get("ORDER_PAYMENT_TIMEOUT_MINUTES");
            var rule = original.get("DEFAULT_CANCELLATION_RULE");
            var update = Map.of("version", timeout.version(), "value", 91, "reason", "调整支付期限");
            ok("PUT", timeoutPath, shop.owner().token(), update, 403);
            assertThat(ok("PUT", timeoutPath, admin, update, 200).path("version").asInt()).isEqualTo(timeout.version() + 1);
            ok("PUT", timeoutPath, admin, update, 409);
            var rulePath = "/admin/settings/DEFAULT_CANCELLATION_RULE";
            ok("PUT", rulePath, admin, Map.of("version", rule.version(), "value",
                    Map.of("beforeCheckInRatio", 1.3, "afterCheckInRatio", 0.1, "roundingMode", "HALF_UP"),
                    "reason", "超范围"), 400);
            var updated = ok("PUT", rulePath, admin, Map.of("version", rule.version(), "value",
                    Map.of("beforeCheckInRatio", 0.11, "afterCheckInRatio", 0.1, "roundingMode", "HALF_UP"),
                    "reason", "新退款比例"), 200);

            ok("POST", "/orders/" + firstOrder + "/cancel", customer.identity().token(), Map.of(), 200);
            long nextOrder = createOrder(shop, customer, LocalDate.now(SHANGHAI));
            var newOrder = ok("POST", "/institution/orders/" + nextOrder + "/accept", shop.owner().token(), null, 200);
            var before = java.time.Instant.parse(originalOrder.path("payDeadlineAt").asString());
            var after = java.time.Instant.parse(newOrder.path("payDeadlineAt").asString());
            assertThat(after.minus(Duration.ofMinutes(91))).isBetween(java.time.Instant.now().minusSeconds(10), java.time.Instant.now());
            assertThat(order(admin, firstOrder).path("order").path("payDeadlineAt").asString()).isEqualTo(before.toString());
            assertThat(order(admin, firstOrder).path("cancellationRule")).isEqualTo(previousRule);
            assertThat(order(admin, nextOrder).path("cancellationRule")).isEqualTo(updated.path("value"));
            assertThat(count("""
                    SELECT COUNT(*) FROM admin_audit_log WHERE action='PLATFORM_SETTING_UPDATED'
                    AND reason IN ('调整支付期限','新退款比例') AND admin_account_id=(SELECT id FROM account WHERE phone=?)
                    """, ADMIN)).isGreaterThanOrEqualTo(2);
        } finally {
            original.forEach((key, row) -> db.update("""
                    UPDATE platform_setting SET setting_value=CAST(? AS JSON),version=?,updated_by=?,updated_at=?
                    WHERE setting_key=?
                    """, row.value(), row.version(), row.updatedBy(), row.updatedAt(), key));
        }
    }

    @Test
    void handlesOverdueOrdersThroughExistingWorkflowsAndAuditsOperators() {
        var shop = institution("Asia/Shanghai");
        var customer = customer();
        String admin = login(ADMIN);
        var accounts = ok("GET", "/admin/accounts?role=CUSTOMER&keyword=" + customer.identity().phone(), admin, null, 200);
        assertThat(accounts.path("total").asInt()).isEqualTo(1);
        assertThat(accounts.path("items").get(0).has("passwordHash")).isFalse();
        ok("GET", "/admin/accounts", shop.owner().token(), null, 403);

        long unpaid = createOrder(shop, customer, LocalDate.now(SHANGHAI));
        ok("POST", "/institution/orders/" + unpaid + "/accept", shop.owner().token(), null, 200);
        ok("POST", "/admin/orders/" + unpaid + "/cancel", admin, Map.of("reason", "未逾期"), 409);
        db.update("UPDATE foster_order SET pay_deadline_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?", unpaid);
        assertListed("PAYMENT_OVERDUE", shop, admin, unpaid);
        assertExceptionSnapshot(admin, "PAYMENT_OVERDUE", unpaid);
        ok("POST", "/admin/orders/" + unpaid + "/cancel", admin, Map.of("reason", "核实支付超时"), 200);
        assertThat(count("SELECT COUNT(*) FROM order_capacity_day WHERE order_id=? AND status='RELEASED'", unpaid)).isEqualTo(1);

        long paid = historicalOrder(shop, customer, "CONFIRMED", "2020-03-07 16:00:00", "2020-03-07 16:00:00", null);
        postLedger(customer, paid, null, "ORDER_PAYMENT", 60, "2020-03-07 16:00:00");
        assertListed("CHECK_IN_OVERDUE", shop, admin, paid);
        assertExceptionSnapshot(admin, "CHECK_IN_OVERDUE", paid);
        var payload = Map.of("requestId", "admin-overdue", "reason", "确认未入住");
        var refund = ok("POST", "/admin/orders/" + paid + "/refund-requests", admin, payload, 200);
        assertThat(refund.path("applicantAccountId").asLong()).isEqualTo(customer.identity().id());
        assertThat(ok("POST", "/admin/orders/" + paid + "/refund-requests", admin, payload, 200).path("id"))
                .isEqualTo(refund.path("id"));
        db.update("UPDATE refund_request SET created_at='2005-01-01 00:00:00' WHERE id=?", refund.path("id").asLong());
        var refundPreview = ok("GET", "/admin/dashboard/overview", admin, null, 200).path("todos").path("refunds").get(0);
        assertThat(refundPreview.path("id")).isEqualTo(refund.path("id"));
        assertThat(refundPreview.path("label")).isEqualTo(refund.path("refundNo"));
        assertThat(refundPreview.path("queuedAt").asString()).isEqualTo("2005-01-01T00:00:00Z");
        assertThat(refundPreview.path("waitSeconds").asLong()).isPositive();
        ok("PATCH", "/admin/refunds/" + refund.path("id").asString(), admin,
                Map.of("decision", "APPROVED", "note", "核对完成", "approvedAmount", 60), 200);
        assertThat(order(admin, paid).path("order").path("status").asString()).isEqualTo("REFUNDED");
        assertThat(ok("GET", "/admin/dashboard/overview", admin, null, 200).path("todos").path("refunds")
                .valueStream().noneMatch(item -> item.path("id").equals(refund.path("id")))).isTrue();

        long stayed = historicalOrder(shop, customer, "CHECKED_IN", "2020-03-07 16:00:00", "2020-03-07 16:00:00", null);
        postLedger(customer, stayed, null, "ORDER_PAYMENT", 60, "2020-03-07 16:00:00");
        assertListed("CHECK_OUT_OVERDUE", shop, admin, stayed);
        assertExceptionSnapshot(admin, "CHECK_OUT_OVERDUE", stayed);
        ok("POST", "/admin/orders/" + stayed + "/check-out", admin,
                Map.of("reason", "拒绝错误时间", "actualCheckoutAt", "2020-03-08T09:00:00Z"), 400);
        ok("POST", "/admin/orders/" + stayed + "/check-out", admin,
                Map.of("reason", "确认已离店", "actualCheckoutAt", "2020-03-09T08:15:00Z"), 200);
        var checkedOut = order(admin, stayed).path("order");
        assertThat(checkedOut.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(checkedOut.path("checkedOutAt").asString()).isEqualTo("2020-03-09T08:15:00Z");
        assertThat(count("""
                SELECT COUNT(*) FROM admin_audit_log WHERE resource_type='ORDER' AND resource_id IN (?,?,?)
                  AND action LIKE 'ORDER_EXCEPTION_%'
                """, unpaid, paid, stayed)).isEqualTo(3);
        assertThat(count("""
                SELECT COUNT(*) FROM order_status_history WHERE order_id IN (?,?,?) AND actor_type='ADMIN' AND reason_text IS NOT NULL
                """, unpaid, paid, stayed)).isEqualTo(4);
    }

    @Test
    void settlesWalletsAndReviewsWithdrawalsWithSiteOwnerIsolation() {
        String admin = login(ADMIN);
        long adminId = ok("GET", "/me", admin, null, 200).path("id").asLong();
        db.update("INSERT INTO site_owner (id, account_id) VALUES (1, ?)", adminId);
        try {
            assertThat(ok("GET", "/me", admin, null, 200).path("siteOwner").asBoolean()).isTrue();
            var staff = ok("POST", "/admin/accounts/administrators", admin,
                    Map.of("phone", phone(), "password", PASSWORD, "reason", "创建财务测试账号"), 200);
            var ordinary = login(staff.path("phone").asString());
            ok("GET", "/admin/finance/revenue", ordinary, null, 403);
            ok("GET", "/admin/finance/withdrawals", ordinary, null, 403);
            ok("PUT", "/admin/finance/commission-rule", ordinary,
                    Map.of("version", 1, "firstRate", ".09", "secondRate", ".06", "thirdRate", ".04", "reason", "验证"), 403);
            ok("PATCH", "/admin/accounts/" + adminId + "/status", admin, Map.of("status", "DISABLED", "reason", "验证保护"), 409);
            ok("PATCH", "/admin/accounts/" + staff.path("id").asText() + "/status", admin,
                    Map.of("status", "DISABLED", "reason", "验证管理员管理"), 200);
            ok("GET", "/me", ordinary, null, 401);
            ok("PATCH", "/admin/accounts/" + staff.path("id").asText() + "/status", admin,
                    Map.of("status", "ACTIVE", "reason", "恢复测试账号"), 200);

            var shop = institution("Asia/Shanghai");
            var otherShop = institution("Asia/Shanghai");
            var customer = customer();
            String client = customer.identity().token();
            String owner = shop.owner().token();
            for (String method : new String[] {"WECHAT", "ALIPAY", "BANK_CARD"}) {
                var payload = Map.of("requestId", UUID.randomUUID().toString(), "amount", "200.00", "method", method);
                var entry = ok("POST", "/wallet/demo-topups", client, payload, 200);
                assertThat(entry.path("topupMethod").asText()).isEqualTo(method);
                assertThat(ok("POST", "/wallet/demo-topups", client, payload, 200).path("id")).isEqualTo(entry.path("id"));
            }
            assertThat(ok("GET", "/wallet", client, null, 200).path("balance").asText()).isEqualTo("600.00");
            for (int index = 0; index < 4; index++) {
                ok("POST", "/wallet/demo-topups", client, Map.of("requestId", UUID.randomUUID().toString(), "amount", "1.00"), 200);
            }

            long oldFinished = historicalOrder(shop, customer, "COMPLETED", "2020-03-07 16:00:00",
                    "2020-03-07 16:00:00", "2020-03-09 08:00:00");
            postLedger(customer, oldFinished, null, "ORDER_PAYMENT", 60, "2020-03-07 16:00:00");
            long legacy = historicalOrder(shop, customer, "CHECKED_IN", "2020-03-07 16:00:00",
                    "2020-03-07 16:00:00", null);
            postLedger(customer, legacy, null, "ORDER_PAYMENT", 60, "2020-03-07 16:00:00");
            var legacyClose = Map.of("reason", "已办理离店", "actualCheckoutAt", "2020-03-09T08:15:00Z");
            ok("POST", "/admin/orders/" + legacy + "/check-out", admin, legacyClose, 200);
            assertThat(count("SELECT COUNT(*) FROM order_settlement WHERE order_id=?", oldFinished)).isZero();
            assertSettlement(legacy, "60.00", "0.00", "4.80", "55.20", 1);

            long order = createOrder(shop, customer, LocalDate.now(SHANGHAI));
            ok("POST", "/institution/orders/" + order + "/accept", owner, null, 200);
            ok("POST", "/orders/" + order + "/payments/wallet", client, null, 200);
            assertThat(count("SELECT COUNT(*) FROM order_settlement WHERE order_id=?", order)).isZero();
            var rule = ok("GET", "/admin/finance/commission-rule", admin, null, 200);
            var rateBody = Map.of("version", rule.path("version").asInt(), "firstRate", ".10", "secondRate", ".06",
                    "thirdRate", ".04", "reason", "核对支付时锁定费率");
            var amended = ok("PUT", "/admin/finance/commission-rule", admin, rateBody, 200);
            ok("PUT", "/admin/finance/commission-rule", admin, rateBody, 409);
            ok("POST", "/institution/orders/" + order + "/check-in", owner, null, 200);
            String checkoutPath = "/institution/orders/" + order + "/check-out";
            var checkouts = parallel("POST", checkoutPath, owner, null, checkoutPath, null);
            assertThat(checkouts).containsExactly(200, 200);
            assertSettlement(order, "60.00", "0.00", "4.80", "55.20", rule.path("version").asInt());

            for (int refundAmount : new int[] {20, 60}) {
                long paid = createOrder(shop, customer, LocalDate.now(SHANGHAI).plusDays(refundAmount));
                ok("POST", "/institution/orders/" + paid + "/accept", owner, null, 200);
                ok("POST", "/orders/" + paid + "/payments/wallet", client, null, 200);
                var refund = ok("POST", "/orders/" + paid + "/refund-requests", client,
                        Map.of("requestId", UUID.randomUUID().toString(), "reason", "测试退款"), 201);
                var decision = Map.of("decision", "APPROVED", "note", "核对无误", "approvedAmount", refundAmount);
                ok("PATCH", "/admin/refunds/" + refund.path("id").asText(), admin, decision, 200);
                assertSettlement(paid, "60.00", refundAmount + ".00", refundAmount == 20 ? "4.00" : "0.00",
                        refundAmount == 20 ? "36.00" : "0.00", amended.path("version").asInt());
            }

            assertBalances(owner, "146.40", "0.00");
            assertBalances(otherShop.owner().token(), "0.00", "0.00");
            ok("GET", "/institution/wallet", client, null, 403);
            String path = "/institution/wallet/withdrawals";
            var first = Map.of("requestId", UUID.randomUUID().toString(), "amount", "100.00");
            var second = Map.of("requestId", UUID.randomUUID().toString(), "amount", "100.00");
            assertThat(parallel("POST", path, owner, first, path, second)).containsExactlyInAnyOrder(200, 409);
            assertBalances(owner, "46.40", "100.00");
            var queue = ok("GET", "/admin/finance/withdrawals?status=PENDING&institutionId=" + shop.id(), admin, null, 200);
            var pending = queue.path("items").get(0);
            assertThat(queue.path("total").asInt()).isEqualTo(1);
            var reviewPath = "/admin/finance/withdrawals/" + pending.path("id").asText();
            var no = Map.of("decision", "REJECTED", "note", "解冻测试");
            // Re-enabling the administrator does not restore the invalidated login.
            ok("PATCH", reviewPath, login(staff.path("phone").asString()), no, 403);
            ok("PATCH", reviewPath, admin, no, 200);
            ok("PATCH", reviewPath, admin, no, 200);
            assertBalances(owner, "146.40", "0.00");
            var finalRequest = Map.of("requestId", UUID.randomUUID().toString(), "amount", "50.00");
            var withdrawal = ok("POST", path, owner, finalRequest, 200);
            assertThat(ok("POST", path, owner, finalRequest, 200).path("id")).isEqualTo(withdrawal.path("id"));
            reviewPath = "/admin/finance/withdrawals/" + withdrawal.path("id").asText();
            var yes = Map.of("decision", "APPROVED", "note", "已模拟到账");
            assertThat(parallel("PATCH", reviewPath, admin, yes, reviewPath, yes)).containsExactly(200, 200);
            assertBalances(owner, "96.40", "0.00");

            var today = LocalDate.now(SHANGHAI).toString();
            var range = "from=" + today + "&to=" + today;
            var platform = ok("GET", "/admin/finance/revenue?institutionId=" + shop.id() + "&" + range, admin, null, 200);
            assertThat(platform.path("commissionAmount").asText()).isEqualTo("13.60");
            assertThat(platform.path("settlements").asInt()).isEqualTo(4);
            var institutionLedger = ok("GET", "/institution/wallet/ledger?" + range, owner, null, 200);
            assertThat(institutionLedger.path("items").size()).isEqualTo(6);
            assertThat(institutionLedger.path("total").asInt()).isEqualTo(8);
            assertThat(institutionLedger.path("items").get(0).path("reviewNote").asText()).isEqualTo("已模拟到账");
            var older = ok("GET", "/institution/wallet/ledger?page=2&" + range, owner, null, 200);
            String orderNo = older.path("items").get(0).path("orderNo").asString();
            String lookup = "/institution/wallet/ledger?" + range + "&orderNo=" + orderNo.substring(3).toUpperCase(java.util.Locale.ROOT);
            var matches = ok("GET", lookup, owner, null, 200);
            assertThat(matches.path("total").asInt()).isEqualTo(1);
            assertThat(matches.path("items").get(0).path("orderNo").asString()).isEqualTo(orderNo);
            assertThat(ok("GET", lookup, otherShop.owner().token(), null, 200).path("total").asInt()).isZero();
            assertThat(ok("GET", "/institution/wallet/ledger?orderNo=_", owner, null, 200).path("total").asInt()).isZero();
            var customerLedger = ok("GET", "/wallet/ledger?pageSize=20", client, null, 200);
            assertThat(customerLedger.path("items").size()).isEqualTo(6);
            db.update("""
                    UPDATE wallet_ledger SET created_at = '2022-01-01 03:00:00'
                    WHERE business_type = 'DEMO_TOPUP' AND wallet_account_id = (
                        SELECT id FROM wallet_account WHERE account_id = ?)
                    """, customer.identity().id());
            var tiedLedger = ok("GET", "/wallet/ledger?from=2022-01-01&to=2022-01-01", client, null, 200);
            long previousId = Long.MAX_VALUE;
            for (JsonNode item : tiedLedger.path("items")) {
                long id = item.path("id").asLong();
                assertThat(id).isLessThan(previousId);
                previousId = id;
            }
            assertThat(tiedLedger.path("total").asInt()).isEqualTo(7);
            var secondPage = ok("GET", "/wallet/ledger?from=2022-01-01&to=2022-01-01&page=2", client, null, 200);
            assertThat(secondPage.path("items").size()).isEqualTo(1);
            assertThat(secondPage.path("items").get(0).path("id").asLong()).isLessThan(previousId);
            var filtered = ok("GET", "/wallet/ledger?institutionId=" + shop.id() + "&" + range, client, null, 200);
            assertThat(filtered.path("total").asInt()).isEqualTo(5);
            assertThat(ok("GET", "/wallet/ledger?institutionId=" + otherShop.id(), client, null, 200).path("total").asInt()).isZero();
        } finally {
            db.update("DELETE FROM site_owner WHERE account_id = ?", adminId);
            // Restore the rates for repeat runs without deleting versions referenced by orders.
            var current = db.queryForObject("SELECT MAX(version) FROM commission_rule", Integer.class);
            if (current > 1) db.update("""
                    INSERT INTO commission_rule (version, first_rate, second_rate, third_rate) VALUES (?, 0.08, 0.06, 0.04)
                    """, current + 1);
        }
    }

    private void assertBalances(String token, String available, String frozen) {
        var balance = ok("GET", "/institution/wallet", token, null, 200);
        assertThat(balance.path("availableBalance").asText()).isEqualTo(available);
        assertThat(balance.path("frozenBalance").asText()).isEqualTo(frozen);
    }

    private void assertSettlement(long order, String paid, String refunded, String commission, String income, int version) {
        var row = db.queryForMap("""
                SELECT paid_amount, refunded_amount, commission_amount, institution_amount, rule_version
                FROM order_settlement WHERE order_id=?
                """, order);
        assertThat(row.get("paid_amount").toString()).isEqualTo(paid);
        assertThat(row.get("refunded_amount").toString()).isEqualTo(refunded);
        assertThat(row.get("commission_amount").toString()).isEqualTo(commission);
        assertThat(row.get("institution_amount").toString()).isEqualTo(income);
        assertThat(row.get("rule_version")).isEqualTo(version);
    }

    private java.util.List<Integer> parallel(String method, String path, String token, Object first, String secondPath, Object second) {
        var a = CompletableFuture.supplyAsync(() -> request(method, path, token, first));
        var b = CompletableFuture.supplyAsync(() -> request(method, secondPath, token, second));
        return java.util.List.of(a.join().statusCode(), b.join().statusCode());
    }

    private void assertDelta(JsonNode actual, JsonNode baseline, String field, String expected) {
        var delta = new java.math.BigDecimal(actual.path(field).asString())
                .subtract(new java.math.BigDecimal(baseline.path(field).asString()));
        assertThat(delta).isEqualByComparingTo(expected);
    }

    private void assertListed(String exception, Shop shop, String admin, long order) {
        var page = ok("GET", "/admin/orders?exception=" + exception + "&institutionId=" + shop.id(), admin, null, 200);
        assertThat(page.path("items").valueStream().anyMatch(item -> item.path("id").asLong() == order)).isTrue();
    }

    private void assertExceptionSnapshot(String admin, String exception, long order) {
        var snapshot = ok("GET", "/admin/dashboard/overview", admin, null, 200);
        var page = ok("GET", "/admin/orders?exception=" + exception, admin, null, 200);
        assertThat(snapshot.path("orderExceptions").path(exception).asLong()).isEqualTo(page.path("total").asLong()).isPositive();
        assertThat(page.path("items").valueStream().anyMatch(item -> item.path("id").asLong() == order)).isTrue();
    }

    private JsonNode order(String admin, long id) {
        return ok("GET", "/admin/orders/" + id, admin, null, 200);
    }

    private SavedSetting savedSetting(String key) {
        return db.queryForObject("SELECT setting_value,version,updated_by,updated_at FROM platform_setting WHERE setting_key=?",
                (row, index) -> new SavedSetting(row.getString(1), row.getInt(2), row.getObject(3),
                        row.getObject(4, java.time.LocalDateTime.class)), key);
    }

    private long createOrder(Shop shop, Customer customer, LocalDate date) {
        ok("PUT", "/institution/services/" + shop.service() + "/capacity-days", shop.owner().token(),
                Map.of("checkIn", date.toString(), "checkOut", date.plusDays(1).toString()), 200);
        return ok("POST", "/orders", customer.identity().token(), Map.of("serviceId", shop.service(), "petId", customer.pet(),
                "requestId", UUID.randomUUID().toString(), "checkIn", date.toString(), "checkOut", date.plusDays(1).toString()), 201)
                .path("id").asLong();
    }

    private long historicalOrder(Shop shop, Customer customer, String status, String created, String paid, String checkedOut) {
        String number = UUID.randomUUID().toString();
        String checkedIn = status.equals("CHECKED_IN") || status.equals("COMPLETED") ? "2020-03-08 10:00:00" : null;
        db.update("""
                INSERT INTO foster_order (order_no,customer_account_id,institution_id,service_id,pet_id,create_request_id,
                    check_in_date,check_out_date,stay_time_zone,nights,service_name_snapshot,nightly_price_snapshot,total_amount,
                    cancellation_rule_snapshot,status,pay_deadline_at,paid_at,checked_in_at,checked_out_at,created_at)
                VALUES (?,?,?,?,?,?,'2020-03-08','2020-03-09',?,1,'测试',60,60,
                    JSON_OBJECT('version',1,'beforeCheckInRatio',1,'afterCheckInRatio',0.5,'roundingMode','HALF_UP'),
                    ?,'2020-03-08 18:00:00',?,?,?,?)
                """, number, customer.identity().id(), shop.id(), shop.service(), customer.pet(), number, shop.zone(), status,
                paid, checkedIn, checkedOut, created);
        return db.queryForObject("SELECT id FROM foster_order WHERE order_no=?", Long.class, number);
    }

    private long fulfillmentOrder(Shop shop, Customer customer, LocalDate in, LocalDate out, String status) {
        String number = UUID.randomUUID().toString();
        var reference = java.time.LocalDateTime.now(java.time.ZoneOffset.UTC);
        boolean unpaid = status.equals("PENDING_CONFIRMATION");
        var checkedIn = unpaid || status.equals("CONFIRMED") ? null : reference.minusHours(2);
        db.update("""
                INSERT INTO foster_order (order_no,customer_account_id,institution_id,service_id,pet_id,create_request_id,
                    check_in_date,check_out_date,stay_time_zone,nights,service_name_snapshot,nightly_price_snapshot,total_amount,
                    cancellation_rule_snapshot,status,pay_deadline_at,paid_at,checked_in_at,created_at)
                VALUES (?,?,?,?,?,?,?,?,?,DATEDIFF(?,?),'照护',60,60 * DATEDIFF(?,?),
                    JSON_OBJECT('version',1,'beforeCheckInRatio',1,'afterCheckInRatio',0.5,'roundingMode','HALF_UP'),
                    ?,?,?,?,?)
                """, number, customer.identity().id(), shop.id(), shop.service(), customer.pet(), number, in, out, shop.zone(),
                out, in, out, in, status, unpaid ? null : reference.minusHours(3),
                unpaid ? null : reference.minusHours(4), checkedIn, reference.minusHours(5));
        return db.queryForObject("SELECT id FROM foster_order WHERE order_no=?", Long.class, number);
    }

    private long refundRow(long order, Customer customer) {
        db.update("""
                INSERT INTO refund_request (refund_no,order_id,applicant_account_id,request_id,reason,order_status_before,
                    requested_amount,calculation_snapshot)
                VALUES (?,?,?,?, '测试','CONFIRMED',30,JSON_OBJECT())
                """, UUID.randomUUID().toString(), order, customer.identity().id(), UUID.randomUUID().toString());
        return db.queryForObject("SELECT id FROM refund_request WHERE order_id=?", Long.class, order);
    }

    private void postLedger(Customer customer, Long order, Long refund, String type, int amount, String at) {
        db.update("""
                INSERT INTO wallet_ledger (wallet_account_id,business_type,business_no,direction,amount,balance_after,
                    order_id,refund_request_id,created_at)
                SELECT id,?,?,?,?,0,?,?,? FROM wallet_account WHERE account_id=?
                """, type, UUID.randomUUID().toString(), type.equals("ORDER_PAYMENT") ? "DEBIT" : "CREDIT",
                amount, order, refund, at, customer.identity().id());
    }

    private Shop institution(String zone) {
        var owner = identity("INSTITUTION");
        db.update("""
                INSERT INTO institution (owner_account_id,name,description,city_code,address,longitude,latitude,
                    time_zone,contact_name,contact_phone,opening_hours,status)
                VALUES (?, '测试机构','测试','310100','测试',121,31,?,'测试','19900009002',JSON_OBJECT(),'APPROVED')
                """, owner.id(), zone);
        long institution = db.queryForObject("SELECT id FROM institution WHERE owner_account_id=?", Long.class, owner.id());
        long service = ok("POST", "/institution/services", owner.token(), Map.of("name", "照护", "petSpecies", "CAT",
                "nightlyPrice", 60, "defaultCapacity", 4, "description", "测试"), 201).path("id").asLong();
        var available = LocalDate.now(java.time.ZoneId.of(zone)).plusDays(27);
        ok("PUT", "/institution/services/" + service + "/capacity-days", owner.token(),
                Map.of("checkIn", available.toString(), "checkOut", available.plusDays(1).toString()), 200);
        ok("PATCH", "/institution/services/" + service + "/status", owner.token(), Map.of("status", "ACTIVE"), 200);
        return new Shop(owner, institution, service, zone);
    }

    private Customer customer() {
        var person = identity("CUSTOMER");
        long pet = ok("POST", "/pets", person.token(), Map.of("name", "团团", "species", "CAT"), 201).path("id").asLong();
        return new Customer(person, pet);
    }

    private Identity identity(String role) {
        String phone = phone();
        long id = ok("POST", "/auth/register", null, Map.of("phone", phone, "role", role, "password", PASSWORD), 201)
                .path("id").asLong();
        return new Identity(id, login(phone), phone);
    }

    private String login(String phone) {
        return ok("POST", "/auth/login", null, Map.of("phone", phone, "password", PASSWORD), 200).path("accessToken").asString();
    }

    private int count(String sql, Object... parameters) {
        return db.queryForObject(sql, Integer.class, parameters);
    }

    private JsonNode ok(String method, String path, String token, Object payload, int status) {
        var response = request(method, path, token, payload);
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(status);
        return json.readTree(response.body()).path("data");
    }

    private HttpResponse<String> request(String method, String path, String token, Object payload) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(12)).header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        var body = payload == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload));
        return http.sendAsync(builder.method(method, body).build(), HttpResponse.BodyHandlers.ofString()).join();
    }

    private static String phone() {
        return "199" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    private record Identity(long id, String token, String phone) {
    }

    private record Customer(Identity identity, long pet) {
    }

    private record Shop(Identity owner, long id, long service, String zone) {
    }

    private record SavedSetting(String value, int version, Object updatedBy, java.time.LocalDateTime updatedAt) {
    }
}
