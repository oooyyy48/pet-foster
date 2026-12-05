package com.pawneighbors.foster.account;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.service.AdminBootstrap;
import com.pawneighbors.foster.account.service.AdminBootstrapProperties;
import com.pawneighbors.foster.admin.mapper.AdminPermissionMapper;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.admin.model.PlatformSettingKey;
import com.pawneighbors.foster.admin.service.AdminPermissionService;
import com.pawneighbors.foster.admin.service.PlatformSettingService;
import com.pawneighbors.foster.admin.service.SiteOwnerService;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        classes = {com.pawneighbors.foster.FosterApplication.class, PhaseOneMySqlTest.TestClockConfig.class},
        properties = {"foster.jwt.secret=phase-one-test-secret-only-32-bytes", "foster.jwt.ttl=PT30S"})
class PhaseOneMySqlTest {
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String ADMIN_PHONE = phone();
    private static final String TEST_PASSWORD = "local-fixture-" + Long.toUnsignedString(RANDOM.nextLong(), 36);

    @LocalServerPort int port;
    @Autowired JdbcTemplate jdbc;
    @Autowired ObjectMapper json;
    @Autowired PlatformSettingService settings;
    @Autowired AdminPermissionService permissions;
    @Autowired MutableClock clock;
    @Autowired AccountMapper accountMapper;
    @Autowired AdminPermissionMapper permissionMapper;
    @Autowired PasswordEncoder passwordEncoder;
    @Autowired TransactionTemplate transaction;
    @Autowired SiteOwnerService owners;

    private final HttpClient client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @DynamicPropertySource
    static void isolatedDatabase(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN_PHONE);
        registry.add("foster.bootstrap.admin-password", () -> TEST_PASSWORD);
        registry.add("foster.bootstrap.grant-assistant-message-read", () -> true);
    }

    @Test
    void bindsExistingAdministratorWithCurrentPasswordAndKeepsMinimumForCreation() {
        String existingPhone = phone();
        String existingPassword = "legacy-pass";
        var existingHash = passwordEncoder.encode(existingPassword);
        jdbc.update("INSERT INTO account (phone, password_hash, role) VALUES (?, ?, 'ADMIN')", existingPhone, existingHash);
        var accountId = jdbc.queryForObject("SELECT id FROM account WHERE phone = ?", Long.class, existingPhone);
        String newPhone = phone();
        var shortPasswordCreation = new AdminBootstrap(new AdminBootstrapProperties(newPhone, existingPassword, false, false),
                accountMapper, permissionMapper, passwordEncoder, transaction, owners);
        assertThatThrownBy(() -> shortPasswordCreation.run(null)).isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("at least 12 characters");
        assertThat(accountMapper.existsForBootstrap(newPhone)).isFalse();

        var bootstrap = new AdminBootstrap(new AdminBootstrapProperties(existingPhone, existingPassword, false, true),
                accountMapper, permissionMapper, passwordEncoder, transaction, owners);
        try {
            bootstrap.run(null);
            bootstrap.run(null);
            assertThat(owners.isOwner(accountId)).isTrue();
            var account = accountMapper.findForLogin(existingPhone);
            assertThat(account.getNickname()).isEqualTo("oyzx");
            assertThat(account.getPasswordHash()).isEqualTo(existingHash);
        } finally {
            jdbc.update("DELETE FROM site_owner WHERE account_id = ?", accountId);
        }
    }

    @Test
    void exercisesRegistrationLoginRolesAuditAndRevocation() throws Exception {
        var customerPhone = phone();
        var institutionPhone = phone();
        var nickname = "寄养用户";
        var email = customerPhone + "@example.com";
        var customer = check(send("POST", "/auth/register", Map.of("phone", "+86" + customerPhone,
                "password", TEST_PASSWORD, "role", "CUSTOMER", "nickname", " " + nickname + " ", "email", email),
                null, 201), "OK").path("data");
        assertThat(customer.path("nickname").asString()).isEqualTo(nickname);
        assertThat(customer.path("email").asString()).isEqualTo(email);
        var institution = register(institutionPhone, "INSTITUTION", 201);
        check(register(customerPhone, "CUSTOMER", 409), "PHONE_ALREADY_REGISTERED");
        check(register(phone(), "ADMIN", 400), "INVALID_REQUEST");
        check(register("invalid", "CUSTOMER", 400), "INVALID_REQUEST");
        check(send("POST", "/auth/register", Map.of("phone", phone(), "password", "short", "role", "CUSTOMER"),
                null, 400), "INVALID_REQUEST");
        check(send("POST", "/auth/register", Map.of("phone", phone(), "password", TEST_PASSWORD,
                "role", "CUSTOMER", "email", "invalid-email"), null, 400), "INVALID_REQUEST");

        var customerId = customer.path("id").asString();
        var institutionId = json.readTree(institution.body()).path("data").path("id").asString();
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallet_account WHERE account_id = ?", Integer.class, customerId))
                .isEqualTo(1);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM wallet_account WHERE account_id = ?", Integer.class, institutionId))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT password_hash FROM account WHERE id = ?", String.class, customerId))
                .startsWith("$2").isNotEqualTo(TEST_PASSWORD);

        var customerLogin = login(customerPhone, "CUSTOMER");
        assertThat(customerLogin.path("account").path("nickname").asString()).isEqualTo(nickname);
        assertThat(customerLogin.path("account").path("email").asString()).isEqualTo(email);
        var customerToken = customerLogin.path("accessToken").asString();
        var customerMe = check(send("GET", "/me", null, customerToken, 200), "OK").path("data");
        assertThat(customerMe.path("nickname").asString()).isEqualTo(nickname);
        assertThat(customerMe.path("email").asString()).isEqualTo(email);
        var institutionToken = login(institutionPhone, "INSTITUTION").path("accessToken").asString();
        var adminToken = login(ADMIN_PHONE, "ADMIN").path("accessToken").asString();
        check(send("POST", "/auth/login", Map.of("phone", customerPhone, "password", "incorrect-value"), null, 401),
                "BAD_CREDENTIALS");
        check(send("GET", "/institution/me", null, customerToken, 403), "FORBIDDEN");
        var institutionMe = check(send("GET", "/institution/me", null, institutionToken, 200), "OK").path("data");
        assertThat(institutionMe.path("nickname").isNull()).isTrue();
        assertThat(institutionMe.path("email").isNull()).isTrue();
        check(send("GET", "/admin/settings", null, institutionToken, 403), "FORBIDDEN");
        var configured = check(send("GET", "/admin/settings", null, adminToken, 200), "OK").path("data");
        assertThat(configured.size()).isEqualTo(4);
        assertThat(settings.get(PlatformSettingKey.DEFAULT_CANCELLATION_RULE).path("version").asInt()).isPositive();
        assertThat(configured.get(0).path("updatedAt").asString()).endsWith("Z");
        assertThat(jdbc.queryForObject("SELECT @@session.time_zone", String.class)).isEqualTo("+00:00");
        assertThat(jdbc.queryForObject("SELECT CAST('2030-02-03' AS DATE)", LocalDate.class)).isEqualTo(LocalDate.of(2030, 2, 3));
        assertThat(jdbc.queryForObject("SELECT last_login_at IS NOT NULL FROM account WHERE id = ?", Boolean.class, customerId))
                .isTrue();

        long adminId = jdbc.queryForObject("SELECT id FROM account WHERE phone = ?", Long.class, ADMIN_PHONE);
        permissions.require(new CurrentActor(adminId, ADMIN_PHONE, AccountRole.ADMIN), AdminPermission.ASSISTANT_MESSAGE_READ);
        assertThatThrownBy(() -> permissions.require(new CurrentActor(Long.parseLong(customerId), customerPhone, AccountRole.CUSTOMER),
                AdminPermission.ASSISTANT_MESSAGE_READ)).isInstanceOf(BusinessException.class);

        var statusPath = "/admin/accounts/" + customerId + "/status";
        check(send("PATCH", statusPath, Map.of("status", "DISABLED", "reason", "Phase one fixture"), adminToken, 200), "OK");
        check(send("GET", "/me", null, customerToken, 401), "UNAUTHENTICATED");
        assertThat(jdbc.queryForObject("""
                SELECT JSON_UNQUOTE(JSON_EXTRACT(change_summary, '$.after'))
                FROM admin_audit_log WHERE resource_id = ? AND action = 'ACCOUNT_STATUS_CHANGED'
                """, String.class, customerId)).isEqualTo("DISABLED");

        clock.advance(Duration.ofSeconds(30));
        check(send("GET", "/me", null, institutionToken, 401), "UNAUTHENTICATED");
    }

    private HttpResponse<String> register(String phone, String role, int expectedStatus) throws Exception {
        return send("POST", "/auth/register", Map.of("phone", phone, "password", TEST_PASSWORD, "role", role), null, expectedStatus);
    }

    @Test
    void rotatesAndConsumesRecoveryCodesAndRevokesOldSessions() throws Exception {
        var customerPhone = phone();
        var customerId = check(register(customerPhone, "CUSTOMER", 201), "OK").path("data").path("id").asString();
        var token = login(customerPhone, "CUSTOMER").path("accessToken").asString();
        var settingsPath = "/me/recovery-code";
        var completePath = "/auth/recovery/complete";
        var newPassword = TEST_PASSWORD + "-changed";
        check(send("GET", settingsPath, null, null, 401), "UNAUTHENTICATED");
        assertThat(check(send("GET", settingsPath, null, token, 200), "OK").path("data").path("configured").asBoolean())
                .isFalse();
        check(send("POST", settingsPath, Map.of("currentPassword", "incorrect"), token, 400), "WRONG_CURRENT_PASSWORD");
        var issuePayload = Map.of("currentPassword", TEST_PASSWORD);
        var issued = send("POST", settingsPath, issuePayload, token, 200);
        assertThat(issued.headers().firstValue("Cache-Control")).contains("no-store");
        var firstCode = check(issued, "OK").path("data").path("recoveryCode").asString();
        var replacement = check(send("POST", settingsPath, issuePayload, token, 200), "OK").path("data")
                .path("recoveryCode").asString();
        assertThat(replacement).matches("[A-Za-z0-9_-]{32}").isNotEqualTo(firstCode);
        assertThat(jdbc.queryForObject("SELECT recovery_code_hash FROM account WHERE id = ?", String.class, customerId))
                .matches("[0-9a-f]{64}");
        var status = check(send("GET", settingsPath, null, token, 200), "OK").path("data");
        assertThat(status.path("configured").asBoolean()).isTrue();
        assertThat(status.has("recoveryCode")).isFalse();
        check(send("POST", completePath,
                Map.of("recoveryCode", firstCode, "newPassword", newPassword, "confirmPassword", newPassword),
                null, 400), "RECOVERY_UNAVAILABLE");
        var reset = Map.of("recoveryCode", replacement, "newPassword", newPassword, "confirmPassword", newPassword);
        check(send("POST", completePath, reset, null, 200), "OK");
        check(send("POST", completePath, reset, null, 400), "RECOVERY_UNAVAILABLE");
        check(send("GET", "/me", null, token, 401), "UNAUTHENTICATED");
        check(send("POST", "/auth/login", Map.of("phone", customerPhone, "password", TEST_PASSWORD), null, 401), "BAD_CREDENTIALS");
        check(send("POST", "/auth/login", Map.of("phone", customerPhone, "password", newPassword), null, 200), "OK");
    }

    private JsonNode login(String phone, String role) throws Exception {
        var data = check(send("POST", "/auth/login", Map.of("phone", phone, "password", TEST_PASSWORD),
                null, 200), "OK").path("data");
        assertThat(data.path("account").path("role").asString()).isEqualTo(role);
        return data;
    }

    private JsonNode check(HttpResponse<String> response, String code) {
        var body = json.readTree(response.body());
        assertThat(body.path("code").asString()).isEqualTo(code);
        return body;
    }

    private HttpResponse<String> send(String method, String path, Object body, String token, int expectedStatus) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(10)).header("X-Request-Id", "phase1-verify")
                .header("Content-Type", "application/json");
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        var result = client.send(request.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(),
                HttpResponse.BodyHandlers.ofString());
        assertThat(result.statusCode()).as("%s %s", method, path).isEqualTo(expectedStatus);
        assertThat(result.headers().firstValue("X-Request-Id")).contains("phase1-verify");
        return result;
    }

    private static String phone() {
        return "199" + (10_000_000 + RANDOM.nextInt(90_000_000));
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class TestClockConfig {
        @Bean @Primary
        MutableClock testClock() {
            return new MutableClock();
        }
    }

    static class MutableClock extends Clock {
        private final AtomicReference<Instant> time = new AtomicReference<>(Instant.parse("2030-01-01T00:00:00Z"));

        void advance(Duration duration) {
            time.updateAndGet(now -> now.plus(duration));
        }

        @Override public ZoneId getZone() { return ZoneOffset.UTC; }
        @Override public Clock withZone(ZoneId zone) { return Clock.fixed(instant(), zone); }
        @Override public Instant instant() { return time.get(); }
    }
}
