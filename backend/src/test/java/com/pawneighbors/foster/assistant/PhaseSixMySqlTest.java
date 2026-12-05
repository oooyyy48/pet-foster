package com.pawneighbors.foster.assistant;

import static org.assertj.core.api.Assertions.assertThat;

import com.pawneighbors.foster.assistant.checkpoint.AssistantCheckpoints;
import com.pawneighbors.foster.assistant.client.AssistantModel;
import com.pawneighbors.foster.assistant.client.AssistantProperties;
import com.pawneighbors.foster.assistant.graph.AssistantGraph;
import com.pawneighbors.foster.assistant.job.AssistantMaintenanceJob;
import com.pawneighbors.foster.assistant.mapper.AssistantKnowledgeMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantRunMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReference;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.checkpoint.Checkpoint;
import org.bsc.langgraph4j.checkpoint.CreateOption;
import org.bsc.langgraph4j.checkpoint.MysqlSaver;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "foster.jwt.secret=phase-six-only-integration-test-secret",
        "foster.assistant.model=test-deepseek",
        "foster.assistant.api-key=phase-six-stub-key",
        "foster.assistant.faq-mode=MODEL_COMPARE",
        "foster.assistant.model-timeout=PT2S",
        "foster.assistant.maintenance-delay=PT1H",
        "foster.assistant.checkpoint-retention=P1D"
})
class PhaseSixMySqlTest {
    private static final String ADMIN = phone();
    private static final String PASSWORD = "phase-six-local-test-password";
    private static final String USER_PATH = "/assistant/conversations";
    private static final String ADMIN_PATH = "/admin/assistant";
    private static final AtomicReference<String> INPUT = new AtomicReference<>();
    private static final AtomicReference<String> MODE = new AtomicReference<>("success");
    private static final AtomicLong MODEL_CHOICE = new AtomicLong();
    private static final AtomicReference<CountDownLatch> RECEIVED = new AtomicReference<>();
    private static final AtomicReference<CountDownLatch> RELEASE = new AtomicReference<>();
    private static final HttpServer STUB = createStub();
    @LocalServerPort int port;
    @Autowired ObjectMapper json;
    @Autowired JdbcTemplate db;
    @Autowired AssistantCheckpoints checkpoints;
    @Autowired AssistantMaintenanceJob maintenance;
    @Autowired AssistantKnowledgeMapper knowledge;
    @Autowired AssistantRunMapper runs;
    @Autowired AssistantModel model;
    @Autowired AssistantProperties properties;
    @Autowired AccountIdentityService accounts;
    @Autowired OrderQueryService orders;
    @Autowired Clock clock;

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();

    @DynamicPropertySource
    static void settings(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> System.getenv("FOSTER_TEST_DB_URL"));
        registry.add("spring.datasource.username", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"));
        registry.add("spring.datasource.password", () -> System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        registry.add("foster.bootstrap.admin-phone", () -> ADMIN);
        registry.add("foster.bootstrap.admin-password", () -> PASSWORD);
        registry.add("foster.assistant.base-url", () -> "http://127.0.0.1:" + STUB.getAddress().getPort() + "/v1");
    }

    @AfterAll
    static void stopStub() {
        STUB.stop(0);
    }

    @Test
    void routesRealRequestsAndKeepsPrivateDataOutsideModelAndAdminSummaries() {
        String admin = login(ADMIN);
        var one = customer();
        var two = customer();
        long session = session(one.token());
        long otherSession = session(two.token());
        long order = createOrder(one.account());
        String category = "寄养准备-" + UUID.randomUUID();
        var article = article(admin, category, "需要疫苗吗", "请携带疫苗证明。", "疫苗,证明");
        var runnerUp = article(admin, category, "疫苗记录如何保管", "请保留记录。", "疫苗");
        MODEL_CHOICE.set(article);

        String faq = "寄养需要疫苗吗，私人信息 marker-private";
        var result = chat(one.token(), session, "faq-1", faq, null, category);
        assertRun(result, "FAQ", "SUCCESS", null);
        assertThat(result.path("answer").asString()).isEqualTo("请携带疫苗证明。");
        assertThat(INPUT.get()).contains("test-deepseek", "需要疫苗吗").doesNotContain("marker-private", "phase-six-stub-key");
        var again = chat(one.token(), session, "faq-1", faq, null, category);
        assertThat(again.path("run").path("id")).isEqualTo(result.path("run").path("id"));
        api("POST", "/assistant/chat", one.token(), request(session, "faq-1", faq, null, "不同分类"), 409);
        long runId = result.path("run").path("id").asLong();
        assertThat(count("SELECT COUNT(*) FROM assistant_message WHERE run_id=?", runId)).isEqualTo(2);
        api("GET", USER_PATH + "/" + session + "/runs/" + runId, two.token(), null, 404);
        api("GET", USER_PATH + "/" + otherSession + "/runs/" + runId, two.token(), null, 404);
        api("GET", USER_PATH + "/" + session + "/messages", two.token(), null, 404);
        api("POST", "/assistant/chat", two.token(), request(session, "foreign", "疫苗", null, null), 404);

        var own = chat(one.token(), session, "order-1", "查询订单状态", order, null);
        assertRun(own, "ORDER_STATUS", "SUCCESS", null);
        assertThat(own.path("answer").asString()).contains("待机构确认");
        var foreign = chat(two.token(), otherSession, "order-2", "查询订单状态", order, null);
        assertThat(foreign.path("answer").asString()).contains("未找到").doesNotContain("待机构确认");
        var help = chat(one.token(), session, "route-1", "帮我取消订单并退款", order, null);
        assertRun(help, "BUSINESS_GUIDANCE", "SUCCESS", null);
        assertThat(help.path("answer").asString()).contains("退款");
        assertThat(db.queryForObject("SELECT status FROM foster_order WHERE id=?", String.class, order))
                .isEqualTo("PENDING_CONFIRMATION");
        assertThat(count("SELECT COUNT(*) FROM refund_request WHERE order_id=?", order)).isZero();

        var summary = api("GET", ADMIN_PATH + "/conversations/" + session, admin, null, 200);
        assertThat(summary.toString()).doesNotContain("customerAccountId", faq, "marker-private");
        assertThat(api("GET", ADMIN_PATH + "/conversations?intent=BUSINESS_GUIDANCE&runStatus=SUCCESS", admin, null, 200)
                .path("items").isArray()).isTrue();
        assertThat(api("GET", ADMIN_PATH + "/runs?intent=FAQ&conversationId=" + session, admin, null, 200)
                .path("total").asInt()).isEqualTo(1);
        api("GET", ADMIN_PATH + "/health", one.token(), null, 403);
        var readPath = ADMIN_PATH + "/conversations/" + session + "/messages";
        api("POST", readPath, admin, Map.of("reason", "客服记录复核"), 403);
        db.update("INSERT IGNORE INTO admin_permission(account_id, permission_code) SELECT id, 'ASSISTANT_MESSAGE_READ' FROM account WHERE phone=?", ADMIN);
        var messages = api("POST", readPath, admin, Map.of("reason", "客服记录复核"), 200);
        assertThat(messages.toString()).contains("marker-private");
        assertThat(count("""
                SELECT COUNT(*) FROM admin_audit_log WHERE action='ASSISTANT_MESSAGES_READ'
                  AND resource_id=? AND reason='客服记录复核'
                """, session)).isEqualTo(1);
        db.update("DELETE FROM admin_permission WHERE account_id=(SELECT id FROM account WHERE phone=?) AND permission_code='ASSISTANT_MESSAGE_READ'", ADMIN);

        assertThat(api("GET", ADMIN_PATH + "/knowledge?enabled=true&category=" + java.net.URLEncoder.encode(category, StandardCharsets.UTF_8),
                admin, null, 200).path("total").asInt()).isEqualTo(2);
        api("PUT", ADMIN_PATH + "/knowledge/" + article, admin, Map.of("category", category, "question", "需要疫苗吗",
                "answer", "请携带疫苗证明。", "keywords", "疫苗,证明", "enabled", true, "reason", "修订说明"), 200);
        api("PATCH", ADMIN_PATH + "/knowledge/" + article + "/enabled", admin, Map.of("enabled", false, "reason", "更新说明"), 200);
        api("PATCH", ADMIN_PATH + "/knowledge/" + runnerUp + "/enabled", admin, Map.of("enabled", false, "reason", "更新说明"), 200);
        assertRun(chat(one.token(), session, "faq-off", faq, null, category), "FAQ", "DEGRADED", "NO_KNOWLEDGE_MATCH");
        assertThat(count("SELECT COUNT(*) FROM admin_audit_log WHERE resource_type='ASSISTANT_KNOWLEDGE' AND resource_id=?", article))
                .isEqualTo(3);
    }

    @Test
    void deduplicatesWhileRunningAndClassifiesProviderFailures() throws Exception {
        var user = customer();
        long session = session(user.token());
        String category = "联调-" + UUID.randomUUID();
        MODEL_CHOICE.set(article(login(ADMIN), category, "接送流程", "请提前联系机构确认接送时间。", "接送"));
        article(login(ADMIN), category, "接送联系方式", "通过订单联系机构。", "接送");
        MODE.set("hold");
        RECEIVED.set(new CountDownLatch(1));
        RELEASE.set(new CountDownLatch(1));
        var body = request(session, "concurrent", "接送流程？", null, category);
        var pending = send("POST", "/assistant/chat", user.token(), body);
        try {
            assertThat(RECEIVED.get().await(5, TimeUnit.SECONDS)).isTrue();
            assertRun(api("POST", "/assistant/chat", user.token(), body, 200), "FAQ", "RUNNING", null);
            api("POST", "/assistant/chat", user.token(), request(session, "busy", "接送流程", null, category), 409);
        } finally {
            RELEASE.get().countDown();
            MODE.set("success");
        }
        assertRun(data(pending.join(), 200), "FAQ", "SUCCESS", null);
        try {
            MODE.set("auth");
            assertRun(chat(user.token(), session, "auth", "接送流程", null, category), "FAQ", "DEGRADED", "MODEL_AUTHENTICATION");
            var health = api("GET", ADMIN_PATH + "/health", login(ADMIN), null, 200);
            assertThat(health.path("latestModelFailure").asString()).isEqualTo("MODEL_AUTHENTICATION");
            assertThat(health.toString()).doesNotContain("phase-six-stub-key", "raw provider failure");
            MODE.set("invalid");
            assertRun(chat(user.token(), session, "invalid", "接送流程", null, category), "FAQ", "DEGRADED", "UNVERIFIED_MODEL_OUTPUT");
            MODE.set("server");
            assertRun(chat(user.token(), session, "server", "接送流程", null, category), "FAQ", "DEGRADED", "MODEL_UNAVAILABLE");
            MODE.set("timeout");
            assertRun(chat(user.token(), session, "timeout", "接送流程", null, category), "FAQ", "DEGRADED", "MODEL_TIMEOUT");
        } finally {
            MODE.set("success");
        }
    }

    @Test
    void disambiguatesOrdersAndPersistsOwnerOnlyFeedbackAndActions() {
        var user = customer();
        var outsider = customer();
        long conversation = session(user.token());
        long first = createOrder(user.account());
        assertThat(chat(user.token(), conversation, "only", "待支付订单现在什么状态？", null, null)
                .path("action").path("orderId").asText()).isEqualTo(Long.toString(first));
        assertThat(chat(user.token(), conversation, "typo", "查询订单 PF-123", null, null).path("answer").asText())
                .contains("未找到可查询的订单");
        long second = createOrder(user.account());
        var number = db.queryForObject("SELECT order_no FROM foster_order WHERE id=?", String.class, second);
        assertThat(chat(user.token(), conversation, "many", "我的预约进度", null, null).path("action").path("type").asText())
                .isEqualTo("CHOOSE_ORDER");
        assertThat(chat(user.token(), conversation, "conflict", number, first, null).path("action").path("type").asText())
                .isEqualTo("CHOOSE_ORDER");
        long outsideConversation = session(outsider.token());
        assertThat(chat(outsider.token(), outsideConversation, "no-orders", "我的预约进度", null, null).path("answer").asText())
                .contains("未找到可查询的订单");
        assertThat(chat(outsider.token(), outsideConversation, "missing", number, null, null)
                .path("action").path("orderId").isNull()).isTrue();
        var reply = chat(user.token(), conversation, "by-number", number, null, null);
        assertThat(reply.path("action").path("orderId").asText()).isEqualTo(Long.toString(second));
        var followUp = chat(user.token(), conversation, "where", "如何投诉", second, null);
        assertThat(followUp.path("action").path("type").asText()).isEqualTo("OPEN_COMPLAINT_SECTION");

        var run = reply.path("run").path("id").asLong();
        var path = USER_PATH + "/" + conversation + "/runs/" + run;
        api("PUT", path + "/feedback", outsider.token(), Map.of("rating", "HELPFUL"), 404);
        api("PUT", path + "/feedback", user.token(), Map.of("rating", "HELPFUL", "reason", "OFF_TOPIC"), 400);
        api("PUT", path + "/feedback", user.token(), Map.of("rating", "HELPFUL"), 200);
        api("PUT", path + "/feedback", user.token(), Map.of("rating", "HELPFUL"), 200);
        api("PUT", path + "/feedback", user.token(), Map.of("rating", "NOT_HELPFUL", "reason", "MISSING_ENTRY"), 200);
        assertThat(count("SELECT COUNT(*) FROM assistant_feedback WHERE run_id=?", run)).isEqualTo(1);
        assertThat(api("GET", path, user.token(), null, 200).path("feedback").path("reason").asText()).isEqualTo("MISSING_ENTRY");
        assertThat(api("GET", USER_PATH + "/" + conversation + "/messages", user.token(), null, 200).toString())
                .contains("MISSING_ENTRY", "OPEN_ORDER");
        var health = api("GET", ADMIN_PATH + "/health", login(ADMIN), null, 200);
        assertThat(health.path("feedbackCounts").toString()).contains("MISSING_ENTRY").doesNotContain(number);
        assertThat(health.path("runCounts").toString()).contains("CLARIFICATION");

        var old = unfinished(conversation, "legacy", "FAQ", "旧问题");
        db.update("INSERT INTO assistant_message(run_id,role,content) VALUES (?,'ASSISTANT','旧版答复')", old);
        db.update("UPDATE assistant_run_log SET status='SUCCESS', finished_at=UTC_TIMESTAMP(3), duration_ms=0 WHERE id=?", old);
        var legacy = api("GET", USER_PATH + "/" + conversation + "/runs/" + old, user.token(), null, 200);
        assertThat(legacy.path("answer").asText()).isEqualTo("旧版答复");
        assertThat(legacy.path("action").isNull()).isTrue();
        assertThat(legacy.path("feedback").isNull()).isTrue();
    }

    @Test
    void evaluatesRuleAndModelOnSameLabeledFaqs() {
        var user = customer();
        var admin = login(ADMIN);
        long conversation = session(user.token());
        String category = "FAQ标注-" + UUID.randomUUID();
        long vaccine = article(admin, category, "需要疫苗证明吗？", "请携带疫苗证明。", "疫苗，免疫记录，免疫记录");
        article(admin, category, "疫苗去哪里补打", "请联系宠物医院。", "疫苗");
        long disabled = article(admin, category, "毛巾", "旧回答。", "毛巾");
        api("PATCH", ADMIN_PATH + "/knowledge/" + disabled + "/enabled", admin, Map.of("enabled", false, "reason", "旧条目"), 200);
        assertThat(knowledge.search("免疫记录", category).getFirst().score()).isEqualTo(4);
        var cases = List.of(new FaqCase("需要 疫苗证明吗？！ marker-private", vaccine),
                new FaqCase("寄养要带免疫记录吗", vaccine), new FaqCase("疫苗", null),
                new FaqCase("毛巾", null), new FaqCase("问题完全不相关", null));
        var actor = accounts.findActiveActor(user.account());
        for (var mode : FaqMode.values()) {
            MODEL_CHOICE.set(vaccine);
            INPUT.set(null);
            var config = new AssistantProperties(properties.baseUrl(), properties.model(), properties.apiKey(),
                    properties.modelTimeout(), properties.checkpointCreateTables(), properties.checkpointRetention(), mode);
            var graph = new AssistantGraph(checkpoints, model, knowledge, orders, config, clock);
            int correct = 0, wrong = 0, unanswered = 0, calls = 0;
            var times = new java.util.ArrayList<Long>();
            for (var example : cases) {
                long run = unfinished(conversation, UUID.randomUUID().toString(), "FAQ", example.question());
                long start = System.nanoTime();
                var outcome = graph.execute(runs.find(run), actor, example.question(), null, category, false);
                times.add(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start));
                if (java.util.Objects.equals(example.knowledgeId(), outcome.knowledgeId())) correct++;
                if (outcome.knowledgeId() == null) unanswered++;
                else if (!outcome.knowledgeId().equals(example.knowledgeId())) wrong++;
                if (outcome.modelCalledAt() != null) calls++;
            }
            times.sort(Long::compare);
            System.out.printf("FAQ %s correct=%d/%d wrong=%d/%d clarification_or_no_match=%d/%d calls=%d/%d p95=%dms%n",
                    mode, correct, cases.size(), wrong, cases.size(), unanswered, cases.size(), calls, cases.size(),
                    times.get((int) Math.ceil(times.size() * .95) - 1));
            if (mode == FaqMode.RULE_ONLY) {
                assertThat(correct).isEqualTo(cases.size());
                assertThat(calls).isZero();
                assertThat(INPUT.get()).isNull();
            } else {
                assertThat(calls).isEqualTo(2);
                assertThat(INPUT.get()).doesNotContain("marker-private");
            }
        }
        // Evaluation drives graph nodes directly; complete synthetic rows before the maintenance test runs.
        db.update("UPDATE assistant_run_log SET status='FAILED', finished_at=UTC_TIMESTAMP(3), duration_ms=0 WHERE conversation_id=?", conversation);
    }

    private record FaqCase(String question, Long knowledgeId) {
    }

    @Test
    void resumesAnInterruptedProcessAndCleansCheckpointsOfClosedSessions() throws Exception {
        var user = customer();
        long session = session(user.token());
        long order = createOrder(user.account());
        long run = unfinished(session, "interrupted", "ORDER_STATUS", "查询订单状态");
        String graphRun = db.queryForObject("SELECT graph_run_id FROM assistant_run_log WHERE id=?", String.class, run);
        assertThat(checkpoints.healthy()).isTrue();
        var java = Path.of(System.getProperty("java.home"), "bin", "java").toString();
        var process = new ProcessBuilder(java, "-cp", System.getProperty("surefire.test.class.path"), InterruptedGraph.class.getName(),
                Long.toString(session), graphRun, Long.toString(order)).redirectErrorStream(true).start();
        try {
            assertThat(process.waitFor(15, TimeUnit.SECONDS)).isTrue();
            String output = new String(process.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            assertThat(process.exitValue()).as(output).isEqualTo(42);
        } finally {
            process.destroyForcibly();
        }
        maintenance.maintain();
        var result = api("GET", USER_PATH + "/" + session + "/runs/" + run, user.token(), null, 200);
        assertRun(result, "ORDER_STATUS", "SUCCESS", null);
        assertThat(result.path("answer").asString()).contains("待机构确认");
        maintenance.maintain();
        assertThat(count("SELECT COUNT(*) FROM assistant_message WHERE run_id=?", run)).isEqualTo(2);
        api("POST", USER_PATH + "/" + session + "/close", user.token(), null, 200);
        db.update("UPDATE assistant_conversation SET updated_at=UTC_TIMESTAMP(3)-INTERVAL 2 DAY WHERE id=?", session);
        maintenance.maintain();
        assertThat(count("SELECT COUNT(*) FROM LANGRAPH4J_THREAD WHERE thread_name=?", Long.toString(session))).isZero();
        assertThat(api("GET", USER_PATH + "/" + session + "/messages", user.token(), null, 200).path("total").asInt())
                .isEqualTo(2);

        long missing = session(user.token());
        long incomplete = unfinished(missing, "no-checkpoint", "FAQ", "不完整轮次");
        maintenance.maintain();
        assertRun(api("GET", USER_PATH + "/" + missing + "/runs/" + incomplete, user.token(), null, 200),
                "FAQ", "DEGRADED", "RECOVERY_UNAVAILABLE");
    }

    public static class InterruptedGraph {
        public static void main(String[] args) throws Exception {
            var source = new DriverManagerDataSource(System.getenv("FOSTER_TEST_DB_URL"),
                    System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"),
                    System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
            var saver = MysqlSaver.builder().dataSource(source).createOption(CreateOption.CREATE_NONE).build();
            var config = RunnableConfig.builder().threadId(args[0]).build();
            saver.put(config, Checkpoint.builder().id(UUID.randomUUID().toString()).nodeId("route").nextNodeId("order")
                    .state(Map.of("run", args[1], "branch", "ORDER_STATUS", "orderId", args[2])).build());
            Runtime.getRuntime().halt(42);
        }
    }

    private long unfinished(long session, String request, String intent, String text) {
        String graphRun = UUID.randomUUID().toString();
        db.update("""
                INSERT INTO assistant_run_log (conversation_id,request_id,graph_run_id,intent,branch,started_at)
                VALUES (?,?,?,?,?,UTC_TIMESTAMP(3)-INTERVAL 2 MINUTE)
                """, session, request, graphRun, intent, intent);
        long id = db.queryForObject("SELECT id FROM assistant_run_log WHERE graph_run_id=?", Long.class, graphRun);
        db.update("INSERT INTO assistant_message(run_id,role,content) VALUES (?,'USER',?)", id, text);
        return id;
    }

    private void assertRun(JsonNode response, String intent, String status, String failure) {
        var run = response.path("run");
        assertThat(run.path("intent").asString()).isEqualTo(intent);
        assertThat(run.path("status").asString()).as(response.toString()).isEqualTo(status);
        assertThat(run.path("failureCategory").asString(null)).isEqualTo(failure);
    }

    private JsonNode chat(String token, long session, String id, String message, Long order, String category) {
        return api("POST", "/assistant/chat", token, request(session, id, message, order, category), 200);
    }

    private JsonNode request(long session, String id, String message, Long order, String category) {
        var body = json.createObjectNode().put("conversationId", session).put("requestId", id).put("message", message);
        if (order != null) {
            body.put("orderId", order);
        }
        if (category != null) {
            body.put("category", category);
        }
        return body;
    }

    private long article(String admin, String category, String question, String answer, String keywords) {
        return api("POST", ADMIN_PATH + "/knowledge", admin, Map.of("category", category, "question", question,
                "answer", answer, "keywords", keywords, "enabled", true, "reason", "新增知识"), 201).path("id").asLong();
    }

    private long createOrder(long customer) {
        String suffix = UUID.randomUUID().toString();
        db.update("INSERT INTO pet (owner_account_id,name,species) VALUES (?,'测试猫','CAT')", customer);
        long pet = db.queryForObject("SELECT MAX(id) FROM pet WHERE owner_account_id=?", Long.class, customer);
        String phone = phone();
        db.update("INSERT INTO account (phone,password_hash,role) VALUES (?,'test-fixture','INSTITUTION')", phone);
        long owner = db.queryForObject("SELECT id FROM account WHERE phone=?", Long.class, phone);
        db.update("""
                INSERT INTO institution (owner_account_id,name,description,city_code,address,longitude,latitude,
                    time_zone,contact_name,contact_phone,opening_hours)
                VALUES (?, '测试机构','测试','310100','测试',121,31,'Asia/Shanghai','测试','19900009002',JSON_OBJECT())
                """, owner);
        long institution = db.queryForObject("SELECT id FROM institution WHERE owner_account_id=?", Long.class, owner);
        db.update("""
                INSERT INTO service_package (institution_id,name,pet_species,nightly_price,default_capacity,description)
                VALUES (?, '照护','CAT',60,1,'测试')
                """, institution);
        long service = db.queryForObject("SELECT id FROM service_package WHERE institution_id=?", Long.class, institution);
        db.update("""
                INSERT INTO foster_order (order_no,customer_account_id,institution_id,service_id,pet_id,create_request_id,
                    check_in_date,check_out_date,stay_time_zone,nights,service_name_snapshot,nightly_price_snapshot,total_amount,
                    cancellation_rule_snapshot)
                VALUES (?,?,?,?,?,?,'2025-03-08','2025-03-09','Asia/Shanghai',1,'测试',60,60,JSON_OBJECT())
                """, "PF-" + suffix, customer, institution, service, pet, suffix);
        return db.queryForObject("SELECT id FROM foster_order WHERE order_no=?", Long.class, "PF-" + suffix);
    }

    private long session(String token) {
        return api("POST", USER_PATH, token, null, 201).path("id").asLong();
    }

    private Customer customer() {
        String phone = phone();
        long account = api("POST", "/auth/register", null, Map.of("phone", phone, "password", PASSWORD, "role", "CUSTOMER"), 201)
                .path("id").asLong();
        return new Customer(account, login(phone));
    }

    private String login(String phone) {
        return api("POST", "/auth/login", null, Map.of("phone", phone, "password", PASSWORD), 200)
                .path("accessToken").asString();
    }

    private int count(String query, Object... args) {
        return db.queryForObject(query, Integer.class, args);
    }

    private JsonNode api(String method, String path, String token, Object body, int expected) {
        var result = send(method, path, token, body).join();
        assertThat(result.statusCode()).as("%s %s: %s", method, path, result.body()).isEqualTo(expected);
        return data(result, expected);
    }

    private JsonNode data(HttpResponse<String> result, int expected) {
        assertThat(result.statusCode()).as(result.body()).isEqualTo(expected);
        return json.readTree(result.body()).path("data");
    }

    private CompletableFuture<HttpResponse<String>> send(String method, String path, String token, Object body) {
        var builder = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + "/api/v1" + path))
                .timeout(Duration.ofSeconds(12)).header("Content-Type", "application/json");
        if (token != null) {
            builder.header("Authorization", "Bearer " + token);
        }
        return http.sendAsync(builder.method(method, body == null ? HttpRequest.BodyPublishers.noBody()
                : HttpRequest.BodyPublishers.ofString(json.writeValueAsString(body))).build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpServer createStub() {
        try {
            var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.setExecutor(task -> Thread.ofVirtual().start(task));
            server.createContext("/v1/chat/completions", request -> {
                try (request) {
                    INPUT.set(new String(request.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                    String mode = MODE.get();
                    if ("hold".equals(mode)) {
                        RECEIVED.get().countDown();
                        RELEASE.get().await(4, TimeUnit.SECONDS);
                    } else if ("timeout".equals(mode)) {
                        Thread.sleep(3000);
                    }
                    int code = mode.equals("auth") ? 401 : mode.equals("server") ? 503 : 200;
                    String response = code == 200 ? """
                            {"id":"stub","object":"chat.completion","created":1,"model":"test-deepseek",
                             "choices":[{"index":0,"message":{"role":"assistant","content":"%s"},"finish_reason":"stop"}]}
                            """.formatted("invalid".equals(mode) ? "unverified prose" : MODEL_CHOICE.get())
                            : "{\"error\":{\"message\":\"raw provider failure\"}}";
                    byte[] bytes = response.getBytes(StandardCharsets.UTF_8);
                    request.getResponseHeaders().set("Content-Type", "application/json");
                    request.sendResponseHeaders(code, bytes.length);
                    request.getResponseBody().write(bytes);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                }
            });
            server.start();
            return server;
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static String phone() {
        return "199" + ThreadLocalRandom.current().nextInt(10_000_000, 100_000_000);
    }

    private record Customer(long account, String token) {
    }
}
