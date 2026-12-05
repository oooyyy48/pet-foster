package com.pawneighbors.foster.assistant.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.mapper.AccountMapper;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.account.model.AccountStatus;
import com.pawneighbors.foster.assistant.dto.AssistantRequests.Chat;
import com.pawneighbors.foster.assistant.dto.AssistantRequests;
import com.pawneighbors.foster.assistant.dto.AssistantResponses;
import com.pawneighbors.foster.assistant.graph.AssistantRouting;
import com.pawneighbors.foster.assistant.mapper.AssistantConversationMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantMessageMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantFeedbackMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantRunMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.UUID;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AssistantSessions {
    private final AccountMapper accounts;
    private final AssistantConversationMapper conversations;
    private final AssistantRunMapper runs;
    private final AssistantMessageMapper messages;
    private final AssistantFeedbackMapper feedback;
    private final GeneratedIdMapper ids;

    public AssistantSessions(AccountMapper accounts, AssistantConversationMapper conversations, AssistantRunMapper runs,
                             AssistantMessageMapper messages, AssistantFeedbackMapper feedback, GeneratedIdMapper ids) {
        this.accounts = accounts;
        this.conversations = conversations;
        this.runs = runs;
        this.messages = messages;
        this.feedback = feedback;
        this.ids = ids;
    }

    @Transactional
    public AssistantResponses.Session create(CurrentActor actor) {
        actor.requireRole(AccountRole.CUSTOMER);
        conversations.create(actor.id());
        return AssistantResponses.Session.from(conversations.find(ids.lastInsertId()));
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantResponses.Session> list(CurrentActor actor, long page, long size) {
        actor.requireRole(AccountRole.CUSTOMER);
        var result = conversations.listOwned(new Page<>(page, size), actor.id());
        return new PageResult<>(result.getRecords().stream().map(AssistantResponses.Session::from).toList(),
                result.getTotal(), page, size);
    }

    @Transactional(readOnly = true)
    public AssistantResponses.Session detail(CurrentActor actor, long conversationId) {
        return AssistantResponses.Session.from(owned(actor, conversationId));
    }

    @Transactional(readOnly = true)
    public PageResult<AssistantResponses.MessageView> history(CurrentActor actor, long conversationId, long page, long size) {
        owned(actor, conversationId);
        return history(conversationId, page, size, true);
    }

    public PageResult<AssistantResponses.MessageView> history(long conversationId, long page, long size) {
        return history(conversationId, page, size, false);
    }

    private PageResult<AssistantResponses.MessageView> history(long conversationId, long page, long size, boolean customer) {
        var result = messages.list(new Page<>(page, size), conversationId);
        return new PageResult<>(result.getRecords().stream().map(row -> AssistantResponses.MessageView.from(row, customer)).toList(),
                result.getTotal(), page, size);
    }

    @Transactional
    public AssistantResponses.Session close(CurrentActor actor, long conversationId) {
        actor.requireRole(AccountRole.CUSTOMER);
        if (conversations.lockOwned(conversationId, actor.id()) == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (runs.running(conversationId)) {
            throw new BusinessException(ErrorCode.ASSISTANT_BUSY);
        }
        conversations.close(conversationId);
        return AssistantResponses.Session.from(conversations.find(conversationId));
    }

    @Transactional
    public Start start(CurrentActor actor, Chat request) {
        actor.requireRole(AccountRole.CUSTOMER);
        var account = accounts.lockById(actor.id());
        if (account == null || account.getRole() != AccountRole.CUSTOMER || account.getStatus() != AccountStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.UNAUTHENTICATED);
        }
        long conversation = request.conversationId();
        var session = conversations.lockOwned(conversation, actor.id());
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }

        String fingerprint = fingerprint(request);
        var previous = runs.findRequest(conversation, request.requestId());
        if (previous != null) {
            if (previous.graphRunId() == null || !previous.graphRunId().endsWith(":" + fingerprint)) {
                throw new BusinessException(ErrorCode.REQUEST_CONFLICT);
            }
            return new Start(previous, false);
        }
        if (session.status() != ConversationStatus.ACTIVE) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (runs.running(conversation)) {
            throw new BusinessException(ErrorCode.ASSISTANT_BUSY);
        }
        if (runs.recentCount(actor.id()) >= 10) {
            throw new BusinessException(ErrorCode.ASSISTANT_RATE_LIMIT);
        }
        var intent = AssistantRouting.intent(request.message(), request.orderId());
        runs.create(conversation, request.requestId(), UUID.randomUUID() + ":" + fingerprint, intent, intent.name());
        long id = ids.lastInsertId();
        messages.add(id, "USER", request.message());
        conversations.touch(conversation);
        return new Start(runs.find(id), true);
    }

    @Transactional
    public AssistantResponses.Chat finish(Run run, Outcome result) {
        var current = runs.lock(run.id());
        if (current.status() != RunStatus.RUNNING) {
            return response(current);
        }
        messages.add(run.id(), "ASSISTANT", result.answer());
        runs.finish(run.id(), result, result.status(), result.failure() == null ? null : safeSummary(result.failure()));
        conversations.touch(run.conversationId());
        return response(runs.find(run.id()));
    }

    @Transactional(readOnly = true)
    public AssistantResponses.Chat getRun(CurrentActor actor, long conversation, long runId) {
        owned(actor, conversation);
        var run = runs.find(runId);
        if (run == null || run.conversationId() != conversation) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return response(run);
    }

    public AssistantResponses.Chat response(Run run) {
        var view = AssistantResponses.RunView.from(run, true);
        return run.status() == RunStatus.RUNNING ? new AssistantResponses.Chat(view, null, null, null)
                : new AssistantResponses.Chat(view, messages.content(run.id(), "ASSISTANT"),
                    AssistantResponses.Action.from(run.actionType(), run.actionOrderId()), feedback.find(run.id()));
    }

    @Transactional
    public Feedback saveFeedback(CurrentActor actor, long conversation, long runId, AssistantRequests.Feedback request) {
        owned(actor, conversation);
        var run = runs.find(runId);
        if (run == null || run.conversationId() != conversation) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        if (run.status() == RunStatus.RUNNING || messages.content(runId, "ASSISTANT") == null) {
            throw new BusinessException(ErrorCode.STATE_CONFLICT);
        }
        if (request.rating() == FeedbackRating.HELPFUL && request.reason() != null) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
        feedback.save(runId, request.rating(), request.reason());
        return new Feedback(request.rating(), request.reason());
    }

    public Conversation find(long id) {
        var session = conversations.find(id);
        if (session == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return session;
    }

    private Conversation owned(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.CUSTOMER);
        var session = find(id);
        actor.requireOwnership(session.customerAccountId());
        return session;
    }

    private String fingerprint(Chat request) {
        try {
            var digest = java.security.MessageDigest.getInstance("SHA-256");
            String value = request.message().length() + ":" + request.message() + ":" + request.orderId()
                    + ":" + (request.category() == null ? "0:" : "1:" + request.category());
            return java.util.HexFormat.of().formatHex(digest.digest(value.getBytes(java.nio.charset.StandardCharsets.UTF_8)));
        } catch (java.security.NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private String safeSummary(Failure failure) {
        return switch (failure) {
            case MODEL_NOT_CONFIGURED -> "Model configuration unavailable";
            case MODEL_AUTHENTICATION -> "Model authentication failed";
            case MODEL_TIMEOUT -> "Model request timed out";
            case MODEL_RATE_LIMIT -> "Model rate limit reached";
            case MODEL_UNAVAILABLE -> "Model request failed";
            case UNVERIFIED_MODEL_OUTPUT -> "Model output did not match verified choices";
            case NO_KNOWLEDGE_MATCH -> "No enabled knowledge matched";
            case CHECKPOINT_UNAVAILABLE -> "Checkpoint storage unavailable";
            case RECOVERY_UNAVAILABLE -> "Saved run could not be resumed";
            case WORKFLOW_UNAVAILABLE -> "Workflow execution failed";
        };
    }

    public record Start(Run run, boolean created) {
    }
}
