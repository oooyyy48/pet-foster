package com.pawneighbors.foster.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.booking.job.OrderPaymentTimeoutJob;
import com.pawneighbors.foster.notification.mapper.NotificationOutboxMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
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
        "foster.jwt.secret=phase-three-only-for-integration-tests",
        "foster.demo-topup-enabled=true",
        "foster.booking.timeout-scan-delay=PT1H"
})
class PhaseThreeMySqlTest {
    private static final String ADMIN = phone();
    private static final String PASSWORD = "phase-three-local-fixture";
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN);
        registry.add("foster.bootstrap.admin-password", () -> PASSWORD);
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired OrderPaymentTimeoutJob timeout;
    @Autowired NotificationOutboxMapper outbox;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void protectsQuoteAndStayWindowAndConnectsOrderParticipants() throws Exception {
        var fixture = fixture(3, 3);
        var customer = fixture.customer();
        var staff = fixture.institution();
        var first = createBody(fixture, customer, fixture.start().plusDays(1));
        first.put("quoteRevision", ok("POST", "/orders/quote", customer.token(), first, 200).path("quoteRevision").asString());
        db.update("UPDATE service_package SET nightly_price=75 WHERE id=?", fixture.serviceId());
        assertError("POST", "/orders", customer.token(), first, 409, "QUOTE_CHANGED");
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
        first.put("quoteRevision", ok("POST", "/orders/quote", customer.token(), first, 200).path("quoteRevision").asString());
        var order = ok("POST", "/orders", customer.token(), first, 201);
        String id = order.path("id").asString();
        assertThat(ok("GET", "/orders/" + id, customer.token(), null, 200).path("careSnapshot").path("petName").asString())
                .isNotBlank();
        assertError("POST", "/orders", customer.token(), first.deepCopy().put("requestId", UUID.randomUUID().toString()),
                409, "PET_STAY_OVERLAP");
        assertThat(ok("GET", "/institution/orders?keyword=" + order.path("orderNo").asString() + "&sort=PRIORITY",
                staff.token(), null, 200).path("items").size()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM notification_outbox WHERE resource_id=? AND title='新寄养预约'", id)).isEqualTo(1);

        String messages = "/order-conversations/" + id + "/messages";
        var message = Map.of("requestId", UUID.randomUUID().toString(), "content", "What should I bring?");
        var sent = ok("POST", messages, customer.token(), message, 200);
        assertThat(ok("POST", messages, customer.token(), message, 200).path("id")).isEqualTo(sent.path("id"));
        assertThat(ok("GET", messages, staff.token(), null, 200).get(0).path("own").asBoolean()).isFalse();
        assertError("GET", messages, customer().token(), null, 404, "NOT_FOUND");
        assertThat(count("SELECT COUNT(*) FROM notification_outbox WHERE event_key=?", "order:message:" + sent.path("id").asString())).isZero();
        String channel = sent.path("channelId").asString();
        assertThat(ok("GET", "/messages/unread-count", staff.token(), null, 200).path("chat").asLong()).isOne();
        ok("PATCH", "/chat/channels/" + channel + "/read", staff.token(), Map.of("messageIds", List.of(sent.path("id").asString())), 200);
        assertThat(ok("GET", "/messages/unread-count", staff.token(), null, 200).path("chat").asLong()).isZero();
        ok("POST", "/chat/messages/" + sent.path("id").asString() + "/recall", staff.token(), null, 404);
        ok("POST", "/chat/messages/" + sent.path("id").asString() + "/recall", customer.token(), null, 200);
        assertThat(ok("GET", messages, staff.token(), null, 200).get(0).path("recalled").asBoolean()).isTrue();
        var older = ok("POST", messages, customer.token(), Map.of("requestId", "older", "content", "历史记录"), 200);
        db.update("UPDATE order_message SET created_at=CURRENT_TIMESTAMP(3)-INTERVAL 2 MINUTE WHERE id=?",older.path("id").asLong());
        ok("POST", "/chat/messages/" + older.path("id").asString() + "/recall", customer.token(), null, 409);

        db.update("UPDATE foster_order SET confirmation_deadline_at=UTC_TIMESTAMP(3)+INTERVAL 10 MINUTE WHERE id=?", id);
        outbox.remindUpcomingOrderDeadlines();
        outbox.remindUpcomingOrderDeadlines();
        assertThat(count("SELECT COUNT(*) FROM notification_outbox WHERE event_key=?", "order:deadline:" + id + ":PENDING_CONFIRMATION"))
                .isEqualTo(1);
        db.update("UPDATE foster_order SET confirmation_deadline_at=UTC_TIMESTAMP(3)-INTERVAL 1 MINUTE WHERE id=?", id);
        assertError("POST", "/institution/orders/" + id + "/accept", staff.token(), null, 409, "CONFIRMATION_EXPIRED");
        timeout.scan();
        assertThat(status(id)).isEqualTo("CANCELLED");
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();

        var active = ok("POST", "/orders", customer.token(),
                createBody(fixture, customer, fixture.start().plusDays(1)), 201).path("id").asString();
        ok("POST", "/institution/orders/" + active + "/accept", staff.token(), null, 200);
        ok("POST", "/wallet/demo-topups", customer.token(), Map.of("requestId", UUID.randomUUID().toString(), "amount", 100), 200);
        ok("POST", "/orders/" + active + "/payments/wallet", customer.token(), null, 200);
        var renewal = createBody(fixture, customer, fixture.start().plusDays(2))
                .put("checkIn", fixture.start().plusDays(1).toString())
                .put("previousOrderId", active);
        var child = ok("POST", "/orders", customer.token(), renewal, 201).path("id").asString();
        assertThat(ok("GET", "/orders/" + child, customer.token(), null, 200).path("order").path("previousOrderId").asString())
                .isEqualTo(active);
        assertThat(ok("GET", "/admin/dashboard/reconciliation", login(ADMIN), null, 200).has("capacityDays")).isTrue();
    }

    @Test
    void quotesAndCreatesFrozenOrderThenPaysAndRefundsExactlyOnce() throws Exception {
        var fixture = fixture(2, 2);
        var owner = fixture.customer();
        var other = customer();
        var admin = login(ADMIN);
        var create = createBody(fixture, owner, fixture.start().plusDays(2));
        create.put("totalAmount", "0.01");
        assertThat(ok("POST", "/orders/quote", owner.token(), create, 200).path("totalAmount").asString()).isEqualTo("120.00");
        assertThat(ok("GET", "/services/" + fixture.serviceId() + "/availability?checkIn=" + fixture.start()
                + "&checkOut=" + fixture.start().plusDays(2), null, null, 200).path("bookable").asBoolean()).isTrue();
        assertThat(count("SELECT COUNT(*) FROM foster_order WHERE service_id=?", fixture.serviceId())).isZero();

        var order = ok("POST", "/orders", owner.token(), create, 201);
        String id = order.path("id").asString();
        String orderPath = "/orders/" + id;
        assertThat(order.path("totalAmount").asString()).isEqualTo("120.00");
        assertThat(ok("POST", "/orders", owner.token(), create, 201).path("id").asString()).isEqualTo(id);
        assertError("POST", "/orders", owner.token(), create.deepCopy().put("checkOut", fixture.start().plusDays(1).toString()),
                409, "REQUEST_CONFLICT");
        assertThat(count("SELECT COUNT(*) FROM order_capacity_day WHERE order_id=? AND status='HELD'", id)).isEqualTo(2);
        assertError("GET", orderPath, other.token(), null, 404, "NOT_FOUND");
        var foreign = identity("INSTITUTION");
        assertError("GET", "/institution/orders/" + id, foreign.token(), null, 404, "NOT_FOUND");

        db.update("UPDATE service_package SET nightly_price=99, cancellation_rule_override=JSON_SET(cancellation_rule_override, '$.beforeCheckInRatio', 0) WHERE id=?",
                fixture.serviceId());
        ok("POST", "/institution/orders/" + id + "/accept", fixture.institution().token(), null, 200);
        assertThat(ok("GET", "/institution/orders?status=AWAITING_PAYMENT", fixture.institution().token(), null, 200)
                .path("total").asInt()).isEqualTo(1);
        assertError("POST", orderPath + "/payments/wallet", owner.token(), null, 409, "INSUFFICIENT_BALANCE");
        assertThat(status(id)).isEqualTo("AWAITING_PAYMENT");
        assertError("POST", "/wallet/demo-topups", owner.token(),
                Map.of("requestId", UUID.randomUUID().toString(), "amount", "100000000.00"), 400, "AMOUNT_OUT_OF_RANGE");
        var topup = Map.of("requestId", UUID.randomUUID().toString(), "amount", "150.00");
        var creditA = rawAsync("POST", "/wallet/demo-topups", owner.token(), topup);
        var creditB = rawAsync("POST", "/wallet/demo-topups", owner.token(), topup);
        assertThat(List.of(creditA.join().statusCode(), creditB.join().statusCode())).containsExactly(200, 200);
        assertThat(data(creditA.join()).path("id").asString()).isEqualTo(data(creditB.join()).path("id").asString());
        assertError("POST", "/wallet/demo-topups", other.token(), topup, 409, "REQUEST_CONFLICT");

        // Fail the order update after the debit and ledger insert have executed.
        long numericId = Long.parseLong(id);
        String trigger = "phase3_pay_" + numericId;
        db.execute("""
                CREATE TRIGGER %s BEFORE UPDATE ON foster_order FOR EACH ROW
                BEGIN
                    IF NEW.id = %d AND NEW.status = 'CONFIRMED' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Phase 3 payment rollback fixture';
                    END IF;
                END
                """.formatted(trigger, numericId));
        try {
            assertError("POST", orderPath + "/payments/wallet", owner.token(), null, 500, "INTERNAL_ERROR");
            assertThat(balance(owner)).isEqualByComparingTo("150.00");
            assertThat(count("SELECT COUNT(*) FROM wallet_ledger WHERE order_id=?", id)).isZero();
            assertThat(status(id)).isEqualTo("AWAITING_PAYMENT");
        } finally {
            db.execute("DROP TRIGGER " + trigger);
        }

        var firstPay = rawAsync("POST", orderPath + "/payments/wallet", owner.token(), null);
        var secondPay = rawAsync("POST", orderPath + "/payments/wallet", owner.token(), null);
        assertThat(firstPay.join().statusCode()).isEqualTo(200);
        assertThat(secondPay.join().statusCode()).isEqualTo(200);
        assertThat(balance(owner)).isEqualByComparingTo("30.00");
        assertThat(count("SELECT COUNT(*) FROM wallet_ledger WHERE order_id=? AND business_type='ORDER_PAYMENT'", id)).isEqualTo(1);

        var apply = Map.of("requestId", "refund-original", "reason", "计划变更");
        var refund = ok("POST", orderPath + "/refund-requests", owner.token(), apply, 201);
        assertThat(refund.path("calculation").path("maximumAmount").asString()).isEqualTo("90.00");
        assertThat(ok("POST", orderPath + "/refund-requests", owner.token(), apply, 201).path("id").asString())
                .isEqualTo(refund.path("id").asString());
        var refundPath = "/admin/refunds/" + refund.path("id").asString();
        ok("PATCH", refundPath, admin, Map.of("decision", "REJECTED", "note", "请补充"), 200);
        assertThat(status(id)).isEqualTo("CONFIRMED");
        var second = ok("POST", orderPath + "/refund-requests", owner.token(),
                Map.of("requestId", "refund-again", "reason", "已补充", "requestedAmount", "80.00"), 201);
        refundPath = "/admin/refunds/" + second.path("id").asString();
        assertError("PATCH", refundPath, admin, Map.of("decision", "APPROVED", "note", "审批", "approvedAmount", 81),
                400, "AMOUNT_OUT_OF_RANGE");
        var decision = Map.of("decision", "APPROVED", "note", "审批", "approvedAmount", 75);
        var firstDecision = rawAsync("PATCH", refundPath, admin, decision);
        var secondDecision = rawAsync("PATCH", refundPath, admin, decision);
        assertThat(firstDecision.join().statusCode()).isEqualTo(200);
        assertThat(secondDecision.join().statusCode()).isEqualTo(200);
        assertThat(balance(owner)).isEqualByComparingTo("105.00");
        assertThat(count("SELECT COUNT(*) FROM wallet_ledger WHERE order_id=? AND business_type='ORDER_REFUND'", id)).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM order_capacity_day WHERE order_id=? AND status='RELEASED'", id)).isEqualTo(2);
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
        var detail = ok("GET", orderPath, owner.token(), null, 200);
        assertThat(detail.path("order").path("status").asString()).isEqualTo("REFUNDED");
        assertThat(detail.path("timeline").size()).isEqualTo(7);
        assertThat(ok("GET", "/wallet/ledger", owner.token(), null, 200).path("total").asInt()).isEqualTo(3);
        assertThat(ok("GET", "/orders?status=REFUNDED", owner.token(), null, 200).path("total").asInt()).isEqualTo(1);
        assertThat(count("SELECT COUNT(*) FROM admin_audit_log WHERE resource_type='REFUND_REQUEST' AND resource_id=?",
                second.path("id").asString())).isEqualTo(1);
        assertThat(ok("GET", orderPath + "/refund-requests", owner.token(), null, 200).size()).isEqualTo(2);
        assertThat(ok("GET", "/admin/refunds?status=APPROVED", admin, null, 200).path("items").isArray()).isTrue();
    }

    @Test
    void competingBookingsNeverOversellAndMissingNightLeavesNoHold() throws Exception {
        var fixture = fixture(1, 1);
        var customer = fixture.customer();
        var other = customer();
        var missing = createBody(fixture, customer, fixture.start().plusDays(2));
        assertError("POST", "/orders/quote", customer.token(), missing, 409, "NO_AVAILABILITY");
        assertError("POST", "/orders", customer.token(), missing, 409, "NO_AVAILABILITY");
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
        assertThat(count("SELECT COUNT(*) FROM foster_order WHERE service_id=?", fixture.serviceId())).isZero();

        var contenderA = rawAsync("POST", "/orders", customer.token(), createBody(fixture, customer, fixture.start().plusDays(1)));
        var contenderB = rawAsync("POST", "/orders", other.token(), createBody(fixture, other, fixture.start().plusDays(1)));
        assertThat(List.of(contenderA.join().statusCode(), contenderB.join().statusCode())).containsExactlyInAnyOrder(201, 409);
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isEqualTo(1);
        String id = data(contenderA.join().statusCode() == 201 ? contenderA.join() : contenderB.join()).path("id").asString();
        ok("POST", "/institution/orders/" + id + "/reject", fixture.institution().token(), Map.of("reason", "无法接待"), 200);
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();

        var body = createBody(fixture, customer, fixture.start().plusDays(1));
        var duplicateA = rawAsync("POST", "/orders", customer.token(), body);
        var duplicateB = rawAsync("POST", "/orders", customer.token(), body);
        assertThat(List.of(duplicateA.join().statusCode(), duplicateB.join().statusCode())).containsExactly(201, 201);
        String current = data(duplicateA.join()).path("id").asString();
        assertThat(data(duplicateB.join()).path("id").asString()).isEqualTo(current);
        ok("POST", "/orders/" + current + "/cancel", customer.token(), null, 200);
        ok("POST", "/orders/" + current + "/cancel", customer.token(), null, 200);
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
    }

    @Test
    void failureOnSecondHoldRollsBackTheFirstNightAndOrder() throws Exception {
        var fixture = fixture(2, 1);
        var body = createBody(fixture, fixture.customer(), fixture.start().plusDays(2));
        long secondDay = db.queryForObject("SELECT id FROM service_capacity_day WHERE service_id=? AND stay_date=?",
                Long.class, fixture.serviceId(), fixture.start().plusDays(1));
        String trigger = "phase3_hold_" + secondDay;
        db.execute("""
                CREATE TRIGGER %s BEFORE INSERT ON order_capacity_day FOR EACH ROW
                BEGIN
                    IF NEW.capacity_day_id = %d THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Phase 3 rollback fixture';
                    END IF;
                END
                """.formatted(trigger, secondDay));
        try {
            assertError("POST", "/orders", fixture.customer().token(), body, 500, "INTERNAL_ERROR");
            assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
            assertThat(count("SELECT COUNT(*) FROM foster_order WHERE service_id=?", fixture.serviceId())).isZero();
            assertThat(count("""
                    SELECT COUNT(*) FROM order_capacity_day h JOIN service_capacity_day d ON d.id=h.capacity_day_id
                    WHERE d.service_id=?
                    """, fixture.serviceId())).isZero();
        } finally {
            db.execute("DROP TRIGGER " + trigger);
        }
        ok("POST", "/orders", fixture.customer().token(), body, 201);
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isEqualTo(2);
    }

    @Test
    void paymentCompetesWithTimeoutWithoutDebitOrDuplicateRelease() throws Exception {
        var fixture = fixture(1, 1);
        var owner = fixture.customer();
        ok("POST", "/wallet/demo-topups", owner.token(), Map.of("requestId", UUID.randomUUID().toString(), "amount", 100), 200);
        String id = ok("POST", "/orders", owner.token(), createBody(fixture, owner, fixture.start().plusDays(1)), 201)
                .path("id").asString();
        ok("POST", "/institution/orders/" + id + "/accept", fixture.institution().token(), null, 200);
        db.update("UPDATE foster_order SET pay_deadline_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?", id);
        var pay = rawAsync("POST", "/orders/" + id + "/payments/wallet", owner.token(), null);
        var job = CompletableFuture.runAsync(timeout::scan);
        assertThat(pay.join().statusCode()).isEqualTo(409);
        assertThat(json.readTree(pay.join().body()).path("code").asString()).isEqualTo("PAYMENT_EXPIRED");
        job.join();
        timeout.scan();
        assertThat(status(id)).isEqualTo("CANCELLED");
        assertThat(balance(owner)).isEqualByComparingTo("100.00");
        assertThat(count("SELECT COUNT(*) FROM wallet_ledger WHERE order_id=?", id)).isZero();
        assertThat(count("SELECT SUM(reserved) FROM service_capacity_day WHERE service_id=?", fixture.serviceId())).isZero();
        assertThat(count("SELECT COUNT(*) FROM order_status_history WHERE order_id=? AND reason_code='PAYMENT_TIMEOUT'", id))
                .isEqualTo(1);
    }

    @Test
    void locationApprovalSerializesAgainstBookingAndDoesNotChangeTheAddressOfOpenStays() throws Exception {
        var fixture = fixture(1, 2);
        var owner = fixture.institution();
        var customer = fixture.customer();
        String admin = login(ADMIN);
        String institutionId = ok("GET", "/institution/profile", owner.token(), null, 200).path("id").asString();
        String draft = ok("POST", "/institution/location-change-requests", owner.token(), Map.of(
                "address", "新寄养地点", "cityCode", "310101", "longitude", 121.471, "latitude", 31.233,
                "coordinateSystem", "GCJ02"), 201).path("id").asString();
        var decision = Map.of("decision", "APPROVED", "note", "位置已核实");
        String decisionPath = "/admin/institutions/reviews/" + draft;
        String publicPath = "/institutions/" + institutionId;
        assertThat(ok("GET", publicPath, null, null, 200).path("address").asString()).isEqualTo("测试地址");

        var place = rawAsync("POST", "/orders", customer.token(), createBody(fixture, customer, fixture.start().plusDays(1)));
        var approve = rawAsync("PATCH", decisionPath, admin, decision);
        var order = place.join();
        var resolution = approve.join();
        assertThat(order.statusCode()).as(order.body()).isEqualTo(201);
        assertThat(resolution.statusCode()).as(resolution.body()).isIn(200, 409);
        assertThat(ok("GET", publicPath, null, null, 200).path("address").asString())
                .isEqualTo(resolution.statusCode() == 200 ? "新寄养地点" : "测试地址");

        var orderId = data(order).path("id").asString();
        if (resolution.statusCode() == 200) {
            // Explicitly test the opposite order too: a committed booking blocks a later approval.
            draft = ok("POST", "/institution/location-change-requests", owner.token(), Map.of(
                    "address", "另一拟变更地址", "cityCode", "310101", "longitude", 121.472, "latitude", 31.235,
                    "coordinateSystem", "GCJ02"), 201).path("id").asString();
            decisionPath = "/admin/institutions/reviews/" + draft;
            resolution = rawAsync("PATCH", decisionPath, admin, decision).join();
        }
        assertThat(resolution.statusCode()).isEqualTo(409);
        assertThat(json.readTree(resolution.body()).path("code").asString()).isEqualTo("LOCATION_CHANGE_HAS_OPEN_ORDERS");
        var latest = ok("GET", "/institution/location-change-requests/latest", owner.token(), null, 200);
        assertThat(latest.path("status").asString()).isEqualTo("PENDING");
        var oldAddress = latest.path("previousLocation").path("address").asString();
        var newAddress = latest.path("profileSnapshot").path("address").asString();
        assertThat(ok("GET", publicPath, null, null, 200).path("address").asString()).isEqualTo(oldAddress);
        ok("POST", "/orders/" + orderId + "/cancel", customer.token(), null, 200);
        ok("PATCH", decisionPath, admin, decision, 200);
        ok("POST", "/orders", customer.token(), createBody(fixture, customer, fixture.start().plusDays(1)), 201);
        assertThat(ok("GET", publicPath, null, null, 200).path("address").asString()).isEqualTo(newAddress);
    }

    private Fixture fixture(int nights, int capacity) throws Exception {
        var owner = identity("INSTITUTION");
        db.update("""
                INSERT INTO institution (owner_account_id, name, description, city_code, address, longitude, latitude,
                    time_zone, contact_name, contact_phone, opening_hours, status)
                VALUES (?, '阶段三', '集成测试', '310100', '测试地址', 121, 31, 'Asia/Shanghai', '测试', '19900009002',
                    JSON_OBJECT(), 'APPROVED')
                """, owner.id());
        long institution = db.queryForObject("SELECT id FROM institution WHERE owner_account_id=?", Long.class, owner.id());
        db.update("""
                INSERT INTO service_package (institution_id,name,pet_species,nightly_price,default_capacity,description,
                    cancellation_rule_override,status)
                VALUES (?, '测试套餐', 'CAT', 60.00, ?, '集成测试套餐',
                    JSON_OBJECT('version',1,'beforeCheckInRatio',0.75,'afterCheckInRatio',0.5,'roundingMode','HALF_UP'),'ACTIVE')
                """, institution, capacity);
        long service = db.queryForObject("SELECT id FROM service_package WHERE institution_id=?", Long.class, institution);
        var start = LocalDate.now(SHANGHAI).plusDays(4);
        for (int i = 0; i < nights; i++) {
            db.update("INSERT INTO service_capacity_day(service_id,stay_date,capacity) VALUES (?,?,?)",
                    service, start.plusDays(i), capacity);
        }
        return new Fixture(owner, customer(), service, start);
    }

    private tools.jackson.databind.node.ObjectNode createBody(Fixture fixture, Identity customer, LocalDate end) {
        return json.createObjectNode().put("serviceId", fixture.serviceId()).put("petId", customer.petId())
                .put("requestId", UUID.randomUUID().toString()).put("checkIn", fixture.start().toString())
                .put("checkOut", end.toString());
    }

    private Identity customer() throws Exception {
        var identity = identity("CUSTOMER");
        long pet = ok("POST", "/pets", identity.token(), Map.of("name", "测试猫", "species", "CAT"), 201).path("id").asLong();
        return new Identity(identity.id(), identity.token(), pet);
    }

    private Identity identity(String role) throws Exception {
        String phone = phone();
        long id = ok("POST", "/auth/register", null, Map.of("phone", phone, "role", role, "password", PASSWORD), 201).path("id").asLong();
        return new Identity(id, login(phone), 0);
    }

    private String login(String phone) {
        return ok("POST", "/auth/login", null, Map.of("phone", phone, "password", PASSWORD), 200).path("accessToken").asString();
    }

    private String status(String id) {
        return db.queryForObject("SELECT status FROM foster_order WHERE id=?", String.class, id);
    }

    private BigDecimal balance(Identity identity) {
        return db.queryForObject("SELECT balance FROM wallet_account WHERE account_id=?", BigDecimal.class, identity.id());
    }

    private int count(String sql, Object... args) {
        return db.queryForObject(sql, Integer.class, args);
    }

    private void assertError(String method, String path, String bearer, Object payload, int status, String code) {
        var response = rawAsync(method, path, bearer, payload).join();
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(status);
        assertThat(json.readTree(response.body()).path("code").asString()).isEqualTo(code);
    }

    private JsonNode ok(String method, String path, String bearer, Object payload, int status) {
        var response = rawAsync(method, path, bearer, payload).join();
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(status);
        return data(response);
    }

    private JsonNode data(HttpResponse<String> response) {
        return json.readTree(response.body()).path("data");
    }

    private CompletableFuture<HttpResponse<String>> rawAsync(String method, String path, String bearer, Object payload) {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(12)).header("Content-Type", "application/json");
        if (bearer != null) {
            request.header("Authorization", "Bearer " + bearer);
        }
        var body = payload == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload));
        return http.sendAsync(request.method(method, body).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String phone() {
        return "199" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    private record Identity(long id, String token, long petId) {
    }

    private record Fixture(Identity institution, Identity customer, long serviceId, LocalDate start) {
    }
}
