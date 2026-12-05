package com.pawneighbors.foster.booking;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.media.job.MediaCleanupJob;
import com.pawneighbors.foster.notification.job.NotificationDeliveryJob;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicReference;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
@org.springframework.context.annotation.Import(PhaseFourMySqlTest.ClockConfig.class)
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "foster.jwt.secret=phase-four-for-integration-tests-only",
        "foster.demo-topup-enabled=true", "foster.booking.timeout-job-enabled=false",
        "foster.notification.delivery-delay=PT1H", "foster.media.cleanup-delay=PT1H"
})
class PhaseFourMySqlTest {
    private static final String ADMIN = phone();
    private static final String PASSWORD = "phase-four-only-test-password";
    private static final String PNG = "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+aFxsAAAAASUVORK5CYII=";
    private static final ZoneId ZONE = ZoneId.of("Asia/Shanghai");
    @TempDir static Path uploads;

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN);
        registry.add("foster.bootstrap.admin-password", () -> PASSWORD);
        registry.add("foster.upload-root", () -> uploads.toString());
    }

    @LocalServerPort int port;
    @Autowired JdbcTemplate db;
    @Autowired ObjectMapper json;
    @Autowired NotificationDeliveryJob delivery;
    @Autowired MediaCleanupJob cleanup;
    @Autowired TestClock clock;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @Test
    void completesStayAndKeepsPrivateMediaWhileReviewsAndComplaintsRemainIndependent() throws Exception {
        var stay = paidStay();
        var other = identity("CUSTOMER");
        var outsider = identity("INSTITUTION");
        var orderPath = "/orders/" + stay.order();
        var ownerPath = "/institution" + orderPath;
        ok("POST", orderPath + "/reviews", stay.customer().token(), Map.of("stars", 5, "content", "很好"), 409);
        ok("POST", ownerPath + "/check-in", outsider.token(), null, 404);
        var firstCheckIn = ok("POST", ownerPath + "/check-in", stay.owner().token(), null, 200);
        assertThat(ok("POST", ownerPath + "/check-in", stay.owner().token(), null, 200).path("checkedInAt").asString())
                .isEqualTo(firstCheckIn.path("checkedInAt").asString());

        var file = upload(stay.owner(), "stay.png", "image/png", Base64.getDecoder().decode(PNG));
        var video = upload(stay.owner(), "stay.mp4", "video/mp4", new byte[]{0,0,0,16,'f','t','y','p','i','s','o','m',0,0,0,0});
        var health = Map.of("recordDate", stay.start().toString(), "appetiteStatus", "LOW", "energyStatus", "NORMAL",
                "stoolStatus", "NORMAL", "abnormal", true, "fileIds", List.of(file, video));
        var report = ok("POST", ownerPath + "/health-records", stay.owner().token(), health, 201);
        assertThat(report.path("media").size()).isEqualTo(2);
        ok("POST", ownerPath + "/health-records", stay.owner().token(), health, 409);
        assertThat(ok("GET", orderPath + "/health-records", stay.customer().token(), null, 200).size()).isEqualTo(1);
        ok("GET", orderPath + "/health-records", other.token(), null, 404);
        assertThat(send("GET", "/media/" + video, stay.customer().token(), null).headers().firstValue("Content-Type"))
                .contains("video/mp4");
        assertThat(send("GET", "/media/" + file, other.token(), null).statusCode()).isEqualTo(404);

        var checkout = ok("POST", ownerPath + "/check-out", stay.owner().token(), null, 200);
        assertThat(checkout.path("status").asString()).isEqualTo("COMPLETED");
        assertThat(checkout.path("checkedOutAt").asString()).endsWith("Z");
        assertThat(holds(stay)).containsExactly("CONSUMED", "RELEASED", "RELEASED");

        var review = Map.of("stars", 5, "content", "照护及时");
        var ratingA = async("POST", orderPath + "/reviews", stay.customer().token(), review);
        var ratingB = async("POST", orderPath + "/reviews", stay.customer().token(), review);
        assertThat(List.of(ratingA.join().statusCode(), ratingB.join().statusCode())).containsExactlyInAnyOrder(201, 409);
        var rating = ok("GET", orderPath + "/reviews", stay.customer().token(), null, 200);
        String replyPath = "/institution/reviews/" + rating.path("id").asString() + "/reply";
        ok("PUT", replyPath, outsider.token(), Map.of("content", "回复"), 404);
        ok("PUT", replyPath, stay.owner().token(), Map.of("content", "谢谢"), 200);
        var publicReviews = ok("GET", "/institutions/" + stay.institution() + "/reviews", null, null, 200);
        assertThat(publicReviews.path("total").asInt()).isEqualTo(1);
        var publicReview = publicReviews.path("items").get(0);
        assertThat(publicReview.path("orderId").isNull()).isTrue();
        assertThat(publicReview.path("reply").asString()).isEqualTo("谢谢");
        assertThat(count("SELECT rating_sum FROM institution WHERE id=?", stay.institution())).isEqualTo(5);

        var favorite = "/favorites/" + stay.institution();
        ok("PUT", favorite, stay.customer().token(), null, 200);
        ok("DELETE", favorite, stay.customer().token(), null, 200);
        assertThat(ok("GET", "/favorites", stay.customer().token(), null, 200).path("total").asInt()).isZero();
        ok("PUT", favorite, stay.customer().token(), null, 200);
        assertThat(ok("GET", "/favorites", stay.customer().token(), null, 200).path("total").asInt()).isEqualTo(1);

        var complaint = ok("POST", orderPath + "/complaints", stay.customer().token(),
                Map.of("category", "SERVICE", "description", "请协助核对约定"), 201);
        String cid = complaint.path("complaint").path("id").asString();
        String adminPath = "/admin/complaints/" + cid;
        String admin = login(ADMIN);
        db.update("UPDATE complaint SET created_at='2005-01-01 00:00:00' WHERE id=?", cid);
        String unresolvedPath = "/admin/complaints?unresolved=true";
        int unresolvedCount = ok("GET", unresolvedPath, admin, null, 200).path("total").asInt();
        assertThat(unresolvedCount).isPositive();
        assertThat(ok("GET", "/admin/dashboard/overview", admin, null, 200).path("overview").path("openComplaints").asInt())
                .isEqualTo(unresolvedCount);
        ok("GET", unresolvedPath + "&status=RESOLVED", admin, null, 400);
        ok("GET", unresolvedPath, stay.owner().token(), null, 403);
        ok("GET", "/complaints/" + cid, other.token(), null, 404);
        ok("POST", "/institution/complaints/" + cid + "/responses", outsider.token(), Map.of("content", "越权"), 404);
        ok("POST", "/institution/complaints/" + cid + "/responses", stay.owner().token(), Map.of("content", "机构说明"), 200);
        ok("POST", adminPath + "/notes", admin, Map.of("content", "内部核对"), 200);
        ok("PATCH", adminPath, admin, Map.of("status", "IN_PROGRESS", "reason", "开始核对"), 200);
        assertThat(ok("GET", unresolvedPath, admin, null, 200).path("total").asInt()).isEqualTo(unresolvedCount);
        var preview = ok("GET", "/admin/dashboard/overview", admin, null, 200).path("todos").path("complaints").get(0);
        assertThat(preview.path("id").asString()).isEqualTo(cid);
        assertThat(preview.path("status").asString()).isEqualTo("IN_PROGRESS");
        assertThat(preview.path("queuedAt").asString()).isEqualTo("2005-01-01T00:00:00Z");
        assertThat(preview.has("description")).isFalse();
        var closed = ok("PATCH", adminPath, admin, Map.of("status", "RESOLVED", "reason", "双方确认"), 200);
        assertThat(ok("GET", unresolvedPath, admin, null, 200).path("total").asInt()).isEqualTo(unresolvedCount - 1);
        assertThat(ok("GET", "/admin/dashboard/overview", admin, null, 200).path("todos").path("complaints")
                .valueStream().noneMatch(item -> item.path("id").asString().equals(cid))).isTrue();
        assertThat(closed.path("history").size()).isEqualTo(4);
        assertThat(ok("GET", "/complaints/" + cid, stay.customer().token(), null, 200).path("history").size()).isEqualTo(3);
        assertThat(ok("GET", "/institution/complaints?status=RESOLVED", stay.owner().token(), null, 200)
                .path("total").asInt()).isEqualTo(1);
        assertThat(ok("GET", "/admin/complaints?status=RESOLVED", admin, null, 200).path("total").asInt()).isPositive();
        assertThat(db.queryForObject("SELECT status FROM foster_order WHERE id=?", String.class, stay.order())).isEqualTo("COMPLETED");
        assertThat(count("SELECT COUNT(*) FROM refund_request WHERE order_id=?", stay.order())).isZero();
    }

    @Test
    void recordsNormalDepartureAndPreventsCrossOrderMediaReuse() throws Exception {
        var stay = paidStay();
        var owner = stay.owner().token();
        var path = "/institution/orders/" + stay.order();
        ok("POST", path + "/check-in", owner, null, 200);
        var linked = upload(stay.owner(), "private.png", "image/png", Base64.getDecoder().decode(PNG));
        var health = Map.of("recordDate", stay.start().toString(), "appetiteStatus", "NORMAL", "energyStatus", "NORMAL",
                "stoolStatus", "NORMAL", "abnormal", false, "fileIds", List.of(linked));
        ok("POST", path + "/health-records", owner, health, 201);

        long service = db.queryForObject("SELECT service_id FROM foster_order WHERE id=?", Long.class, stay.order());
        var other = identity("CUSTOMER");
        long pet = ok("POST", "/pets", other.token(), Map.of("name", "另一只猫", "species", "CAT"), 201).path("id").asLong();
        long otherOrder = ok("POST", "/orders", other.token(), Map.of("serviceId", service, "petId", pet,
                "requestId", UUID.randomUUID().toString(), "checkIn", stay.start().toString(),
                "checkOut", stay.start().plusDays(3).toString()), 201).path("id").asLong();
        var otherPath = "/institution/orders/" + otherOrder;
        ok("POST", otherPath + "/accept", owner, null, 200);
        ok("POST", "/wallet/demo-topups", other.token(), Map.of("requestId", UUID.randomUUID().toString(), "amount", 200), 200);
        ok("POST", "/orders/" + otherOrder + "/payments/wallet", other.token(), null, 200);
        ok("POST", otherPath + "/check-in", owner, null, 200);
        ok("POST", otherPath + "/health-records", owner, health, 409);
        assertThat(send("GET", "/media/" + linked, other.token(), null).statusCode()).isEqualTo(404);

        var initialTime = clock.instant();
        try {
            clock.set(initialTime.plus(Duration.ofDays(3)));
            ok("POST", path + "/check-out", login(stay.owner().phone()), null, 200);
            assertThat(holds(stay)).containsExactly("CONSUMED", "CONSUMED", "CONSUMED");
        } finally {
            clock.set(initialTime);
        }
    }

    @Test
    void afterCheckinRefundCanBeRejectedThenApprovedAndSettlesRemainingNights() throws Exception {
        var stay = paidStay();
        String owner = stay.owner().token();
        String customer = stay.customer().token();
        String admin = login(ADMIN);
        var order = "/orders/" + stay.order();
        var institution = "/institution" + order;
        ok("POST", institution + "/check-in", owner, null, 200);
        var first = ok("POST", order + "/refund-requests", customer,
                Map.of("requestId", "refund-1", "reason", "提前离店"), 201);
        assertThat(first.path("orderStatusBefore").asString()).isEqualTo("CHECKED_IN");
        assertThat(first.path("calculation").path("maximumAmount").asString()).isEqualTo("90.00");
        ok("POST", institution + "/check-out", owner, null, 409);
        ok("PATCH", "/admin/refunds/" + first.path("id").asString(), admin,
                Map.of("decision", "REJECTED", "note", "请补充"), 200);
        assertThat(ok("GET", order, customer, null, 200).path("order").path("status").asString()).isEqualTo("CHECKED_IN");
        assertThat(holds(stay)).containsExactly("HELD", "HELD", "HELD");
        var second = ok("POST", order + "/refund-requests", customer,
                Map.of("requestId", "refund-2", "reason", "已补充"), 201);
        ok("POST", institution + "/health-records", owner, Map.of("recordDate", stay.start().toString(), "appetiteStatus",
                "NORMAL", "energyStatus", "NORMAL", "stoolStatus", "NORMAL", "abnormal", false), 201);
        var checkIn = ok("GET", order, customer, null, 200).path("order").path("checkedInAt").asString();
        String refund = "/admin/refunds/" + second.path("id").asString();
        ok("PATCH", refund, admin, Map.of("decision", "APPROVED", "note", "同意", "approvedAmount", 75), 400);
        var approval = Map.of("decision", "APPROVED", "note", "同意", "approvedAmount", 75, "actualCheckoutAt", checkIn);
        ok("PATCH", refund, admin, approval, 200);
        ok("PATCH", refund, admin, approval, 200);
        var result = ok("GET", order, customer, null, 200).path("order");
        assertThat(result.path("status").asString()).isEqualTo("REFUNDED");
        assertThat(result.path("checkedOutAt").asString()).isEqualTo(checkIn);
        assertThat(holds(stay)).containsExactly("CONSUMED", "RELEASED", "RELEASED");
        assertThat(count("SELECT COUNT(*) FROM wallet_ledger WHERE order_id=? AND business_type='ORDER_REFUND'", stay.order()))
                .isEqualTo(1);
        assertThat(ok("GET", "/wallet", customer, null, 200).path("balance").asString()).isEqualTo("95.00");
    }

    @Test
    void rollsBackFailedHealthWritesAndRetriesNotificationDeliveryWithoutDuplicates() throws Exception {
        var stay = paidStay();
        String owner = stay.owner().token();
        String customer = stay.customer().token();
        String path = "/institution/orders/" + stay.order();
        ok("POST", path + "/check-in", owner, null, 200);
        var health = Map.of("recordDate", stay.start().toString(), "appetiteStatus", "LOW", "energyStatus", "NORMAL",
                "stoolStatus", "NORMAL", "abnormal", true);
        String brokenWrite = "phase4_health_" + stay.order();
        db.execute("""
                CREATE TRIGGER %s BEFORE INSERT ON notification_outbox FOR EACH ROW
                BEGIN
                    IF NEW.resource_id = %d AND NEW.category = 'HEALTH_ABNORMAL' THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Phase 4 rollback fixture';
                    END IF;
                END
                """.formatted(brokenWrite, stay.order()));
        try {
            ok("POST", path + "/health-records", owner, health, 500);
            assertThat(count("SELECT COUNT(*) FROM health_record WHERE order_id=?", stay.order())).isZero();
            assertThat(count("SELECT COUNT(*) FROM notification_outbox WHERE resource_id=? AND category='HEALTH_ABNORMAL'", stay.order()))
                    .isZero();
        } finally {
            db.execute("DROP TRIGGER " + brokenWrite);
        }
        ok("POST", path + "/health-records", owner, health, 201);
        long outboxId = db.queryForObject("SELECT id FROM notification_outbox WHERE resource_id=? AND category='HEALTH_ABNORMAL'",
                Long.class, stay.order());
        String deliveryFault = "phase4_delivery_" + outboxId;
        db.execute("""
                CREATE TRIGGER %s BEFORE INSERT ON notification FOR EACH ROW
                BEGIN
                    IF NEW.outbox_id = %d THEN
                        SIGNAL SQLSTATE '45000' SET MESSAGE_TEXT = 'Phase 4 delivery fixture';
                    END IF;
                END
                """.formatted(deliveryFault, outboxId));
        try {
            delivery.scan();
            assertThat(count("SELECT attempts FROM notification_outbox WHERE id=?", outboxId)).isEqualTo(1);
            assertThat(count("SELECT COUNT(*) FROM notification WHERE outbox_id=?", outboxId)).isZero();
        } finally {
            db.execute("DROP TRIGGER " + deliveryFault);
        }
        db.update("UPDATE notification_outbox SET next_attempt_at=UTC_TIMESTAMP(3) WHERE id=?", outboxId);
        CompletableFuture.allOf(CompletableFuture.runAsync(delivery::scan), CompletableFuture.runAsync(delivery::scan)).join();
        assertThat(count("SELECT COUNT(*) FROM notification WHERE outbox_id=?", outboxId)).isEqualTo(1);

        var items = ok("GET", "/notifications?unreadOnly=true", customer, null, 200).path("items");
        var notification = items.valueStream().filter(item -> item.path("category").asString().equals("HEALTH_ABNORMAL"))
                .findFirst().orElseThrow();
        assertThat(notification.path("resourceId").asString()).isEqualTo(Long.toString(stay.order()));
        String noticePath = "/notifications/" + notification.path("id").asString() + "/read";
        ok("PATCH", noticePath, identity("CUSTOMER").token(), null, 404);
        long before = ok("GET", "/notifications/unread-count", customer, null, 200).path("count").asLong();
        var read = ok("PATCH", noticePath, customer, null, 200);
        assertThat(ok("PATCH", noticePath, customer, null, 200).path("readAt").asString()).isEqualTo(read.path("readAt").asString());
        assertThat(ok("GET", "/notifications/unread-count", customer, null, 200).path("count").asLong()).isEqualTo(before - 1);
    }

    @Test
    void cleansExpiredOrphanFilesAndPreservesLinkedHealthMedia() throws Exception {
        var stay = paidStay();
        var bytes = Base64.getDecoder().decode(PNG);
        String linked = upload(stay.owner(), "linked.png", "image/png", bytes);
        String orphan = upload(stay.owner(), "orphan.png", "image/png", bytes);
        String retry = upload(stay.owner(), "retry.png", "image/png", bytes);
        var path = "/institution/orders/" + stay.order();
        ok("POST", path + "/check-in", stay.owner().token(), null, 200);
        ok("POST", path + "/health-records", stay.owner().token(), Map.of("recordDate", stay.start().toString(),
                "appetiteStatus", "NORMAL", "energyStatus", "NORMAL", "stoolStatus", "NORMAL",
                "abnormal", false, "fileIds", List.of(linked)), 201);
        Path orphanPath = uploads.resolve(db.queryForObject("SELECT relative_path FROM media_file WHERE id=?", String.class, orphan));
        Path retryPath = uploads.resolve(db.queryForObject("SELECT relative_path FROM media_file WHERE id=?", String.class, retry));
        db.update("UPDATE media_file SET created_at=UTC_TIMESTAMP(3)-INTERVAL 2 DAY WHERE id IN (?, ?, ?)", linked, orphan, retry);
        Files.delete(retryPath);
        Files.createDirectory(retryPath);
        Files.writeString(retryPath.resolve("temporary-lock"), "fixture");
        cleanup.scan();
        assertThat(Files.exists(orphanPath)).isFalse();
        assertThat(count("SELECT COUNT(*) FROM media_file WHERE id=?", orphan)).isZero();
        assertThat(count("SELECT COUNT(*) FROM media_file WHERE id=? AND status='PENDING_DELETE'", retry)).isEqualTo(1);
        Files.delete(retryPath.resolve("temporary-lock"));
        Files.delete(retryPath);
        db.update("UPDATE media_file SET updated_at=UTC_TIMESTAMP(3)-INTERVAL 1 SECOND WHERE id=?", retry);
        cleanup.scan();
        assertThat(count("SELECT COUNT(*) FROM media_file WHERE id=?", retry)).isZero();
        assertThat(send("GET", "/media/" + linked, stay.customer().token(), null).statusCode()).isEqualTo(200);
    }

    private List<String> holds(Stay stay) {
        return db.queryForList("""
                SELECT h.status FROM order_capacity_day h JOIN service_capacity_day d ON d.id=h.capacity_day_id
                WHERE h.order_id=? ORDER BY d.stay_date
                """, String.class, stay.order());
    }

    private Stay paidStay() throws Exception {
        var owner = identity("INSTITUTION");
        db.update("""
                INSERT INTO institution (owner_account_id,name,description,city_code,address,longitude,latitude,
                    time_zone,contact_name,contact_phone,opening_hours,status)
                VALUES (?, '测试机构', '集成测试', '310100', '测试地址', 121, 31, 'Asia/Shanghai', '测试',
                    '19900009002', JSON_OBJECT(), 'APPROVED')
                """, owner.id());
        long institution = db.queryForObject("SELECT id FROM institution WHERE owner_account_id=?", Long.class, owner.id());
        long service = ok("POST", "/institution/services", owner.token(), Map.of("name", "照护", "petSpecies", "CAT",
                "nightlyPrice", 60, "defaultCapacity", 2, "description", "测试套餐"), 201).path("id").asLong();
        ok("PATCH", "/institution/services/" + service + "/status", owner.token(), Map.of("status", "ACTIVE"), 200);
        var start = LocalDate.now(clock.withZone(ZONE));
        var end = start.plusDays(3);
        ok("PUT", "/institution/services/" + service + "/capacity-days", owner.token(),
                Map.of("checkIn", start.toString(), "checkOut", end.toString()), 200);
        var customer = identity("CUSTOMER");
        long pet = ok("POST", "/pets", customer.token(), Map.of("name", "团团", "species", "CAT"), 201).path("id").asLong();
        long order = ok("POST", "/orders", customer.token(), Map.of("serviceId", service, "petId", pet,
                "requestId", UUID.randomUUID().toString(), "checkIn", start.toString(), "checkOut", end.toString()), 201)
                .path("id").asLong();
        ok("POST", "/institution/orders/" + order + "/accept", owner.token(), null, 200);
        ok("POST", "/wallet/demo-topups", customer.token(), Map.of("requestId", UUID.randomUUID().toString(), "amount", 200), 200);
        ok("POST", "/orders/" + order + "/payments/wallet", customer.token(), null, 200);
        return new Stay(owner, customer, institution, order, start);
    }

    private String upload(Identity owner, String filename, String mime, byte[] bytes) throws Exception {
        String boundary = "phase4-" + UUID.randomUUID();
        String start = "--" + boundary + "\r\nContent-Disposition: form-data; name=\"purpose\"\r\n\r\nHEALTH_RECORD\r\n"
                + "--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"" + filename
                + "\"\r\nContent-Type: " + mime + "\r\n\r\n";
        String end = "\r\n--" + boundary + "--\r\n";
        var request = request("/media", owner.token()).header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArrays(List.of(start.getBytes(StandardCharsets.UTF_8), bytes,
                        end.getBytes(StandardCharsets.UTF_8)))).build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        assertThat(response.statusCode()).as(response.body()).isEqualTo(201);
        return json.readTree(response.body()).path("data").path("id").asString();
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

    private JsonNode ok(String method, String path, String token, Object payload, int expectedStatus) {
        var response = send(method, path, token, payload);
        assertThat(response.statusCode()).as("%s %s: %s", method, path, response.body()).isEqualTo(expectedStatus);
        return json.readTree(response.body()).path("data");
    }

    private HttpResponse<String> send(String method, String path, String token, Object payload) {
        return async(method, path, token, payload).join();
    }

    private CompletableFuture<HttpResponse<String>> async(String method, String path, String token, Object payload) {
        var builder = request(path, token).header("Content-Type", "application/json");
        var body = payload == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(payload));
        return http.sendAsync(builder.method(method, body).build(), HttpResponse.BodyHandlers.ofString());
    }

    private HttpRequest.Builder request(String path, String token) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(12));
        return token == null ? builder : builder.header("Authorization", "Bearer " + token);
    }

    private static String phone() {
        return "199" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class ClockConfig {
        @Bean @Primary
        TestClock testClock() {
            return new TestClock();
        }
    }

    static class TestClock extends Clock {
        private final AtomicReference<Instant> time =
                new AtomicReference<>(LocalDate.now(ZONE).atTime(12, 0).atZone(ZONE).toInstant());

        void set(Instant instant) {
            time.set(instant);
        }

        @Override public Instant instant() { return time.get(); }
        @Override public ZoneId getZone() { return java.time.ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
    }

    private record Identity(long id, String token, String phone) {
    }

    private record Stay(Identity owner, Identity customer, long institution, long order, LocalDate start) {
    }
}
