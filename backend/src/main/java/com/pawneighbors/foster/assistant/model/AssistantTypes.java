package com.pawneighbors.foster.assistant.model;

import java.time.LocalDateTime;

public final class AssistantTypes {
    private AssistantTypes() {
    }

    public enum Intent { FAQ, ORDER_STATUS, BUSINESS_GUIDANCE }
    public enum RunStatus { RUNNING, SUCCESS, DEGRADED, FAILED }
    public enum ConversationStatus { ACTIVE, CLOSED }
    public enum FaqMode { RULE_ONLY, MODEL_COMPARE }
    public enum AnswerSource { RULE_FAQ, MODEL_FAQ, NO_MATCH, CLARIFICATION, ORDER_STATUS, GUIDANCE, WORKFLOW_FALLBACK }
    public enum ActionType { CHOOSE_ORDER, OPEN_ORDER, OPEN_REFUND_SECTION, OPEN_COMPLAINT_SECTION, OPEN_ORDER_LIST }
    public enum FeedbackRating { HELPFUL, NOT_HELPFUL }
    public enum FeedbackReason { OFF_TOPIC, MISSING_ENTRY, INACCURATE }
    public enum Failure {
        MODEL_NOT_CONFIGURED, MODEL_AUTHENTICATION, MODEL_TIMEOUT, MODEL_RATE_LIMIT, MODEL_UNAVAILABLE,
        UNVERIFIED_MODEL_OUTPUT, NO_KNOWLEDGE_MATCH, CHECKPOINT_UNAVAILABLE, RECOVERY_UNAVAILABLE, WORKFLOW_UNAVAILABLE
    }

    public record Conversation(long id, long customerAccountId, ConversationStatus status, LocalDateTime lastMessageAt,
                               LocalDateTime createdAt, Intent latestIntent, RunStatus latestRunStatus) {
    }

    public record Run(long id, long conversationId, String requestId, String graphRunId, Intent intent, String branch,
                      String modelId, RunStatus status, LocalDateTime startedAt, LocalDateTime finishedAt, Long durationMs,
                      Failure failureCategory, String errorSummary, AnswerSource answerSource, Long knowledgeId,
                      LocalDateTime knowledgeUpdatedAt, ActionType actionType, Long actionOrderId, LocalDateTime modelCalledAt) {
    }

    public record Message(long id, long runId, String role, String content, LocalDateTime createdAt,
                          ActionType actionType, Long actionOrderId, FeedbackRating rating, FeedbackReason feedbackReason) {
    }

    public record Knowledge(long id, String category, String question, String answer, String keywords, boolean enabled,
                            LocalDateTime updatedAt) {
    }

    public record RankedKnowledge(long id, String category, String question, String answer, LocalDateTime updatedAt, int score) {
        public Knowledge candidate() {
            return new Knowledge(id, category, question, answer, null, true, updatedAt);
        }
    }

    public record Outcome(Intent intent, String branch, String answer, String modelId, Failure failure,
                          AnswerSource answerSource, Long knowledgeId, LocalDateTime knowledgeUpdatedAt,
                          ActionType actionType, Long actionOrderId, LocalDateTime modelCalledAt) {
        public RunStatus status() {
            return failure == null ? RunStatus.SUCCESS : RunStatus.DEGRADED;
        }
    }

    public record Feedback(FeedbackRating rating, FeedbackReason reason) {
    }

    public record RunCount(String branch, AnswerSource answerSource, Failure failureCategory, long total) {
    }

    public record FeedbackCount(String branch, Long knowledgeId, FeedbackRating rating, FeedbackReason reason, long total) {
    }
}
