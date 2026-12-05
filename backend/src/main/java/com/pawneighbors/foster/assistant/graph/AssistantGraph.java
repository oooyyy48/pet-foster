package com.pawneighbors.foster.assistant.graph;

import static org.bsc.langgraph4j.action.AsyncEdgeAction.edge_async;
import static org.bsc.langgraph4j.action.AsyncNodeAction.node_async;

import com.pawneighbors.foster.assistant.checkpoint.AssistantCheckpoints;
import com.pawneighbors.foster.assistant.client.AssistantModel;
import com.pawneighbors.foster.assistant.client.AssistantProperties;
import com.pawneighbors.foster.assistant.mapper.AssistantKnowledgeMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import com.pawneighbors.foster.booking.model.OrderStatus;
import com.pawneighbors.foster.booking.service.OrderQueryService;
import com.pawneighbors.foster.booking.service.OrderQueryService.AssistantOrderMatch;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import org.bsc.langgraph4j.CompileConfig;
import org.bsc.langgraph4j.GraphInput;
import org.bsc.langgraph4j.RunnableConfig;
import org.bsc.langgraph4j.StateGraph;
import org.bsc.langgraph4j.state.AgentState;
import org.springframework.stereotype.Service;

@Service
public class AssistantGraph {
    private final AssistantCheckpoints checkpoints;
    private final AssistantModel model;
    private final AssistantKnowledgeMapper knowledge;
    private final OrderQueryService orders;
    private final AssistantProperties properties;
    private final Clock clock;

    public AssistantGraph(AssistantCheckpoints checkpoints, AssistantModel model, AssistantKnowledgeMapper knowledge,
                          OrderQueryService orders, AssistantProperties properties, Clock clock) {
        this.checkpoints = checkpoints;
        this.model = model;
        this.knowledge = knowledge;
        this.orders = orders;
        this.properties = properties;
        this.clock = clock;
    }

    public Outcome execute(Run run, CurrentActor actor, String message, Long orderId, String category, boolean recover) {
        if (!checkpoints.healthy()) {
            return fallback(run, Failure.CHECKPOINT_UNAVAILABLE);
        }
        try {
            var saver = checkpoints.saver();
            var config = RunnableConfig.builder().threadId(Long.toString(run.conversationId())).build();
            var input = new HashMap<String, Object>();
            input.put("run", run.graphRunId());
            if (orderId != null) {
                input.put("orderId", Long.toString(orderId));
            }
            if (category != null) {
                input.put("category", category);
            }
            if (recover) {
                var saved = saver.get(config).orElse(null);
                if (saved == null || !Objects.equals(saved.getState().get("run"), run.graphRunId())) {
                    return fallback(run, Failure.RECOVERY_UNAVAILABLE);
                }
                if (StateGraph.END.equals(saved.getNextNodeId())) {
                    return outcome(run, saved.getState());
                }
            } else {
                checkpoints.pruneCompletedTurn(run.conversationId());
            }
            var graph = new StateGraph<>(AgentState::new)
                    .addNode("route", node_async(state -> Map.of("branch", run.intent().name())))
                    .addNode("faq", node_async(state -> faq(message, (String) state.data().get("category"))))
                    .addNode("order", node_async(state -> order(actor,
                            state.data().get("orderId") instanceof String id ? Long.valueOf(id) : null, message)))
                    .addNode("guidance", node_async(state -> guidance(actor,
                            state.data().get("orderId") instanceof String id ? Long.valueOf(id) : null, message)))
                    .addEdge(StateGraph.START, "route")
                    .addConditionalEdges("route", edge_async(state -> run.intent().name()),
                            Map.of("FAQ", "faq", "ORDER_STATUS", "order", "BUSINESS_GUIDANCE", "guidance"))
                    .addEdge("faq", StateGraph.END).addEdge("order", StateGraph.END).addEdge("guidance", StateGraph.END)
                    .compile(CompileConfig.builder().checkpointSaver(saver).releaseThread(false).build());
            var result = recover ? graph.invoke(GraphInput.resume(), config)
                    : graph.invoke(input, config);
            return outcome(run, result.orElseThrow().data());
        } catch (Exception failure) {
            return fallback(run, recover ? Failure.RECOVERY_UNAVAILABLE : Failure.WORKFLOW_UNAVAILABLE);
        }
    }

    private Map<String, Object> faq(String message, String category) {
        var candidates = knowledge.search(message, category);
        if (candidates.isEmpty()) {
            return report("暂未找到匹配的寄养说明。请换个关键词，或联系机构或平台客服核实。",
                    AnswerSource.NO_MATCH, Failure.NO_KNOWLEDGE_MATCH);
        }
        var first = candidates.getFirst();
        var runnerUpScore = candidates.size() > 1 ? candidates.get(1).score() : 0;
        var rule = first.score() >= 4 && first.score() - runnerUpScore >= 2 ? first : null;
        var answer = rule;
        var source = rule == null ? AnswerSource.CLARIFICATION : AnswerSource.RULE_FAQ;
        Failure failure = null;
        Instant calledAt = null;
        if (properties.faqMode() == FaqMode.MODEL_COMPARE && candidates.size() > 1) {
            if (model.configured()) {
                calledAt = clock.instant();
            }
            var selection = model.selectAnswer(candidates.stream().map(RankedKnowledge::candidate).toList());
            var selected = candidates.stream().filter(item -> Objects.equals(item.id(), selection.knowledgeId())).findFirst();
            if (selection.failure() != null) {
                failure = selection.failure();
            } else if (selected.isPresent()) {
                answer = selected.get();
                source = AnswerSource.MODEL_FAQ;
            } else {
                failure = Failure.UNVERIFIED_MODEL_OUTPUT;
            }
        }
        var result = report(answer == null ? "有几种寄养说明可能相关。请补充你想了解的具体事项。" : answer.answer(), source, failure);
        if (answer != null) {
            result.put("knowledgeId", Long.toString(answer.id()));
            result.put("knowledgeUpdatedAt", answer.updatedAt().toString());
        }
        if (calledAt != null) {
            result.put("model", model.modelId());
            result.put("modelCalledAt", calledAt.toString());
        }
        return result;
    }

    private Map<String, Object> order(CurrentActor actor, Long orderId, String message) {
        if (AssistantRouting.invalidOrderNumber(message)) {
            return orderNotFound();
        }
        var match = orders.assistantOrder(actor, orderId, AssistantRouting.orderNumbers(message));
        return switch (match.match()) {
            case FOUND -> action("目前订单状态为「" + statusLabel(match.order().status()) + "」。请在订单详情查看最新进度。",
                    AnswerSource.ORDER_STATUS, ActionType.OPEN_ORDER, match.order().id());
            case CHOOSE -> action("请先确认要查询哪一笔订单。", AnswerSource.CLARIFICATION, ActionType.CHOOSE_ORDER, null);
            case NOT_FOUND -> orderNotFound();
        };
    }

    private Map<String, Object> orderNotFound() {
        return action("未找到可查询的订单，请在本人订单列表打开订单后再查询。",
                AnswerSource.NO_MATCH, ActionType.OPEN_ORDER_LIST, null);
    }

    private Map<String, Object> guidance(CurrentActor actor, Long orderId, String message) {
        var answer = AssistantRouting.guidance(message);
        if (AssistantRouting.urgent(message)) {
            return report(answer, AnswerSource.GUIDANCE, null);
        }
        if (AssistantRouting.invalidOrderNumber(message)) {
            return orderNotFound();
        }
        var numbers = AssistantRouting.orderNumbers(message);
        var match = orders.assistantOrder(actor, orderId, numbers);
        if (match.match() == AssistantOrderMatch.NOT_FOUND && (orderId != null || !numbers.isEmpty())) {
            return orderNotFound();
        }
        if (match.match() == AssistantOrderMatch.CHOOSE && (orderId != null || !numbers.isEmpty())) {
            return action("请先确认要咨询哪一笔订单。", AnswerSource.CLARIFICATION, ActionType.CHOOSE_ORDER, null);
        }
        if (match.match() != AssistantOrderMatch.FOUND) {
            return action(answer, AnswerSource.GUIDANCE, ActionType.OPEN_ORDER_LIST, null);
        }
        var order = match.order();
        var type = message.contains("投诉") || message.contains("申诉") ? ActionType.OPEN_COMPLAINT_SECTION
                : (message.contains("退款") || message.contains("退费")) && order.paidAt() != null ? ActionType.OPEN_REFUND_SECTION
                : ActionType.OPEN_ORDER;
        return action(answer, AnswerSource.GUIDANCE, type, order.id());
    }

    private String statusLabel(OrderStatus status) {
        return switch (status) {
            case PENDING_CONFIRMATION -> "待机构确认";
            case AWAITING_PAYMENT -> "待支付";
            case CONFIRMED -> "已确认";
            case CHECKED_IN -> "已入住";
            case COMPLETED -> "已完成";
            case REJECTED -> "机构已拒绝";
            case CANCELLED -> "已取消";
            case REFUND_PENDING -> "退款审核中";
            case REFUNDED -> "已退款";
        };
    }

    private Map<String, Object> report(String answer, AnswerSource source, Failure failure) {
        var output = new HashMap<String, Object>();
        output.put("answer", answer);
        output.put("source", source.name());
        if (failure != null) {
            output.put("failure", failure.name());
        }
        return output;
    }

    private Map<String, Object> action(String answer, AnswerSource source, ActionType type, Long orderId) {
        var output = report(answer, source, null);
        output.put("actionType", type.name());
        if (orderId != null) {
            output.put("actionOrderId", Long.toString(orderId));
        }
        return output;
    }

    private Outcome outcome(Run run, Map<String, Object> values) {
        if (!(values.get("answer") instanceof String answer) || answer.isBlank() || answer.length() > 2000) {
            throw new IllegalStateException("Invalid assistant output");
        }
        var failure = values.get("failure") instanceof String name ? Failure.valueOf(name) : null;
        var modelId = values.get("model") instanceof String name ? name : null;
        return new Outcome(run.intent(), run.intent().name(), answer, modelId, failure,
                values.get("source") instanceof String name ? AnswerSource.valueOf(name) : null,
                values.get("knowledgeId") instanceof String id ? Long.valueOf(id) : null,
                values.get("knowledgeUpdatedAt") instanceof String time ? LocalDateTime.parse(time) : null,
                values.get("actionType") instanceof String name ? ActionType.valueOf(name) : null,
                values.get("actionOrderId") instanceof String id ? Long.valueOf(id) : null,
                values.get("modelCalledAt") instanceof String time ? LocalDateTime.ofInstant(Instant.parse(time), ZoneOffset.UTC) : null);
    }

    public Outcome fallback(Run run, Failure reason) {
        return new Outcome(run.intent(), run.intent().name(),
                "智能客服暂时无法完成本次回复。请稍后重试，或通过订单页面和平台客服办理。", null, reason,
                AnswerSource.WORKFLOW_FALLBACK, null, null, null, null, null);
    }
}
