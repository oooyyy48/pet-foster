package com.pawneighbors.foster.assistant.dto;

import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

public final class AssistantResponses {
    private AssistantResponses() {
    }

    public record Session(String id, ConversationStatus status, Instant lastMessageAt, Instant createdAt,
                          Intent latestIntent, RunStatus latestRunStatus) {
        public static Session from(Conversation row) {
            return new Session(Long.toString(row.id()), row.status(), utc(row.lastMessageAt()), utc(row.createdAt()),
                    row.latestIntent(), row.latestRunStatus());
        }
    }

    public record RunView(String id, String conversationId, String requestId, String graphRunId, Intent intent,
                          String branch, String modelId, RunStatus status, Instant startedAt, Instant finishedAt,
                          Long durationMs, Failure failureCategory, String errorSummary, AnswerSource answerSource,
                          String knowledgeId, Instant knowledgeUpdatedAt) {
        public static RunView from(Run row, boolean showRequestId) {
            return new RunView(Long.toString(row.id()), Long.toString(row.conversationId()),
                    showRequestId ? row.requestId() : null, row.graphRunId() == null ? null : row.graphRunId().split(":", 2)[0], row.intent(), row.branch(), row.modelId(),
                    row.status(), utc(row.startedAt()), utc(row.finishedAt()), row.durationMs(), row.failureCategory(), row.errorSummary(),
                    row.answerSource(), showRequestId ? null : textId(row.knowledgeId()),
                    showRequestId ? null : utc(row.knowledgeUpdatedAt()));
        }
    }

    public record Action(ActionType type, String orderId) {
        public static Action from(ActionType type, Long orderId) {
            return type == null ? null : new Action(type, textId(orderId));
        }
    }

    public record MessageView(String id, String runId, String role, String content, Instant createdAt, Action action, Feedback feedback) {
        public static MessageView from(Message row, boolean includeCustomerMetadata) {
            return new MessageView(Long.toString(row.id()), Long.toString(row.runId()), row.role(), row.content(), utc(row.createdAt()),
                    includeCustomerMetadata ? Action.from(row.actionType(), row.actionOrderId()) : null,
                    includeCustomerMetadata && row.rating() != null ? new Feedback(row.rating(), row.feedbackReason()) : null);
        }
    }

    public record Chat(RunView run, String answer, Action action, Feedback feedback) {
    }

    public record FeedbackSummary(String branch, String knowledgeId, FeedbackRating rating, FeedbackReason reason, long total) {
        public static FeedbackSummary from(FeedbackCount row) {
            return new FeedbackSummary(row.branch(), textId(row.knowledgeId()), row.rating(), row.reason(), row.total());
        }
    }

    public record Health(boolean modelConfigured, String modelId, String modelStatus, Failure latestModelFailure,
                         String checkpointStatus, Instant checkedAt, Instant latestModelCallAt, Instant windowStart,
                         List<RunCount> runCounts, List<FeedbackSummary> feedbackCounts) {
    }

    private static String textId(Long value) {
        return value == null ? null : Long.toString(value);
    }

    private static Instant utc(LocalDateTime value) {
        return value == null ? null : value.toInstant(ZoneOffset.UTC);
    }
}
