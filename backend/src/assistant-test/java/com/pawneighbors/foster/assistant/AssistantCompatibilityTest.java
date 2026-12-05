package com.pawneighbors.foster.assistant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import com.sun.net.httpserver.HttpServer;
import dev.langchain4j.model.openai.OpenAiChatModel;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.checkpoint.CreateOption;
import org.bsc.langgraph4j.checkpoint.MysqlSaver;
import org.bsc.langgraph4j.state.AgentState;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

class AssistantCompatibilityTest {
    @Test
    void openAiCompatibleClientUsesChatCompletionsProtocol() throws IOException {
        var requestBody = new AtomicReference<String>();
        var stub = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        stub.createContext("/v1/chat/completions", exchange -> {
            try (exchange) {
                requestBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                byte[] answer = """
                        {"id":"probe","object":"chat.completion","created":1,"model":"probe-model",
                         "choices":[{"index":0,"message":{"role":"assistant","content":"compatible"},"finish_reason":"stop"}]}
                        """.getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, answer.length);
                exchange.getResponseBody().write(answer);
            }
        });
        stub.start();
        try {
            var model = OpenAiChatModel.builder().baseUrl("http://127.0.0.1:" + stub.getAddress().getPort() + "/v1")
                    .apiKey("local-probe-only").modelName("probe-model").timeout(Duration.ofSeconds(5)).maxRetries(0).build();
            assertThat(model.chat("checkpoint probe")).isEqualTo("compatible");
            assertThat(requestBody.get()).contains("probe-model", "checkpoint probe");
        } finally {
            stub.stop(0);
        }
    }

    @Test
    @EnabledIfEnvironmentVariable(named = "FOSTER_TEST_DB_URL", matches = "jdbc:mysql:.+")
    void graphResumesFromMySqlUsingNewSaverAndGraphInstances() throws Exception {
        var dataSource = new DriverManagerDataSource(System.getenv("FOSTER_TEST_DB_URL"),
                System.getenv().getOrDefault("FOSTER_TEST_DB_USER", "root"),
                System.getenv().getOrDefault("FOSTER_TEST_DB_PASSWORD", ""));
        var thread = RunnableConfig.builder().threadId("phase1-" + UUID.randomUUID()).build();
        var initialSaver = MysqlSaver.builder().dataSource(dataSource).createOption(CreateOption.CREATE_IF_NOT_EXISTS).build();
        var first = graph().compile(CompileConfig.builder().checkpointSaver(initialSaver).interruptBefore("answer").build());
        first.invoke(Map.of("question", "test question"), thread);

        var reopened = MysqlSaver.builder().dataSource(dataSource).createOption(CreateOption.CREATE_NONE).build();
        var saved = reopened.get(thread).orElseThrow();
        assertThat(saved.getState()).containsEntry("question", "test question").containsEntry("prepared", true);
        assertThat(saved.getNextNodeId()).isEqualTo("answer");

        var resumed = graph().compile(CompileConfig.builder().checkpointSaver(reopened).build());
        var result = resumed.invoke(GraphInput.resume(), thread).orElseThrow();
        assertThat(result.data()).containsEntry("answer", "recovered");
        assertThat(reopened.get(thread).orElseThrow().getState()).containsEntry("answer", "recovered");
    }

    private StateGraph<AgentState> graph() throws Exception {
        return new StateGraph<>(AgentState::new)
                .addNode("prepare", node_async(state -> Map.of("prepared", true)))
                .addNode("answer", node_async(state -> Map.of("answer", "recovered")))
                .addEdge(StateGraph.START, "prepare").addEdge("prepare", "answer").addEdge("answer", StateGraph.END);
    }
}
