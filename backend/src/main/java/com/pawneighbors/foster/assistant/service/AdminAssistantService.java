package com.pawneighbors.foster.assistant.service;

import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.pawneighbors.foster.account.model.AccountRole;
import com.pawneighbors.foster.admin.model.AdminPermission;
import com.pawneighbors.foster.admin.service.AdminAuditService;
import com.pawneighbors.foster.admin.service.AdminPermissionService;
import com.pawneighbors.foster.assistant.checkpoint.AssistantCheckpoints;
import com.pawneighbors.foster.assistant.client.AssistantModel;
import com.pawneighbors.foster.assistant.client.AssistantProperties;
import com.pawneighbors.foster.assistant.mapper.AssistantFeedbackMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.FaqMode;
import com.pawneighbors.foster.assistant.dto.AssistantRequests;
import com.pawneighbors.foster.assistant.dto.AssistantResponses;
import com.pawneighbors.foster.assistant.mapper.AssistantConversationMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantKnowledgeMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantRunMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.*;
import com.pawneighbors.foster.common.error.BusinessException;
import com.pawneighbors.foster.common.error.ErrorCode;
import com.pawneighbors.foster.common.mapper.GeneratedIdMapper;
import com.pawneighbors.foster.common.web.PageResult;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

@Service
public class AdminAssistantService {
    private final AssistantKnowledgeMapper knowledge;
    private final AssistantConversationMapper conversations;
    private final AssistantRunMapper runs;
    private final AssistantSessions sessions;
    private final AssistantCheckpoints checkpoints;
    private final AssistantModel model;
    private final AssistantProperties properties;
    private final AssistantFeedbackMapper feedback;
    private final GeneratedIdMapper ids;
    private final AdminAuditService audit;
    private final AdminPermissionService permissions;
    private final ObjectMapper json;
    private final Clock clock;

    public AdminAssistantService(AssistantKnowledgeMapper knowledge, AssistantConversationMapper conversations,
                                 AssistantRunMapper runs, AssistantSessions sessions, AssistantCheckpoints checkpoints,
                                 AssistantModel model, GeneratedIdMapper ids, AdminAuditService audit,
                                 AdminPermissionService permissions, ObjectMapper json, Clock clock,
                                 AssistantProperties properties, AssistantFeedbackMapper feedback) {
        this.knowledge = knowledge;
        this.conversations = conversations;
        this.runs = runs;
        this.sessions = sessions;
        this.checkpoints = checkpoints;
        this.model = model;
        this.properties = properties;
        this.feedback = feedback;
        this.ids = ids;
        this.audit = audit;
        this.permissions = permissions;
        this.json = json;
        this.clock = clock;
    }

    public PageResult<KnowledgeView> knowledge(CurrentActor actor, String category, Boolean enabled, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        var result = knowledge.list(new Page<>(page, size), category, enabled);
        return new PageResult<>(result.getRecords().stream().map(KnowledgeView::from).toList(), result.getTotal(), page, size);
    }

    public KnowledgeView knowledge(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return KnowledgeView.from(requireKnowledge(knowledge.find(id)));
    }

    @Transactional
    public KnowledgeView create(CurrentActor actor, AssistantRequests.Knowledge request) {
        actor.requireRole(AccountRole.ADMIN);
        knowledge.create(request, actor.id());
        long id = ids.lastInsertId();
        audit.append(actor, "ASSISTANT_KNOWLEDGE_CREATED", "ASSISTANT_KNOWLEDGE", id, request.reason(),
                json.createObjectNode().put("enabled", request.enabled()));
        return KnowledgeView.from(knowledge.find(id));
    }

    @Transactional
    public KnowledgeView update(CurrentActor actor, long id, AssistantRequests.Knowledge request) {
        actor.requireRole(AccountRole.ADMIN);
        requireKnowledge(knowledge.lock(id));
        knowledge.update(id, request, actor.id());
        audit.append(actor, "ASSISTANT_KNOWLEDGE_UPDATED", "ASSISTANT_KNOWLEDGE", id, request.reason(),
                json.createObjectNode().put("enabled", request.enabled()));
        return KnowledgeView.from(knowledge.find(id));
    }

    @Transactional
    public KnowledgeView enable(CurrentActor actor, long id, AssistantRequests.Enabled request) {
        actor.requireRole(AccountRole.ADMIN);
        var existing = requireKnowledge(knowledge.lock(id));
        if (existing.enabled() != request.enabled()) {
            knowledge.setEnabled(id, request.enabled(), actor.id());
            audit.append(actor, "ASSISTANT_KNOWLEDGE_ENABLED_CHANGED", "ASSISTANT_KNOWLEDGE", id, request.reason(),
                    json.createObjectNode().put("before", existing.enabled()).put("after", request.enabled()));
        }
        return KnowledgeView.from(knowledge.find(id));
    }

    public PageResult<AssistantResponses.Session> conversations(CurrentActor actor, ConversationStatus status, Intent intent,
            RunStatus runStatus, Instant from, Instant to, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        validateRange(from, to);
        var result = conversations.adminList(new Page<>(page, size), status, intent, runStatus, utc(from), utc(to));
        return new PageResult<>(result.getRecords().stream().map(AssistantResponses.Session::from).toList(),
                result.getTotal(), page, size);
    }

    public AssistantResponses.Session conversation(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        return AssistantResponses.Session.from(sessions.find(id));
    }

    @Transactional
    public PageResult<AssistantResponses.MessageView> messages(CurrentActor actor, long conversation,
            AssistantRequests.ReadMessages request, long page, long size) {
        permissions.require(actor, AdminPermission.ASSISTANT_MESSAGE_READ);
        sessions.find(conversation);
        var result = sessions.history(conversation, page, size);
        audit.append(actor, "ASSISTANT_MESSAGES_READ", "ASSISTANT_CONVERSATION", conversation, request.reason(),
                json.createObjectNode().put("page", page).put("pageSize", size));
        return result;
    }

    public PageResult<AssistantResponses.RunView> runs(CurrentActor actor, Long conversation, Intent intent, RunStatus status,
            Instant from, Instant to, long page, long size) {
        actor.requireRole(AccountRole.ADMIN);
        validateRange(from, to);
        var result = runs.adminList(new Page<>(page, size), conversation, intent, status, utc(from), utc(to));
        return new PageResult<>(result.getRecords().stream().map(row -> AssistantResponses.RunView.from(row, false)).toList(),
                result.getTotal(), page, size);
    }

    public AssistantResponses.RunView run(CurrentActor actor, long id) {
        actor.requireRole(AccountRole.ADMIN);
        var row = runs.find(id);
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return AssistantResponses.RunView.from(row, false);
    }

    public AssistantResponses.Health health(CurrentActor actor) {
        actor.requireRole(AccountRole.ADMIN);
        var now = clock.instant();
        var from = now.minusSeconds(7 * 24 * 3600);
        var recent = model.modelId() == null ? null : runs.latestModelRun(model.modelId());
        var lastCall = recent == null ? null : recent.modelCalledAt().toInstant(ZoneOffset.UTC);
        String status = properties.faqMode() != FaqMode.MODEL_COMPARE ? "DISABLED"
                : !model.configured() ? "NOT_CONFIGURED"
                : lastCall == null || lastCall.isBefore(now.minusSeconds(24 * 3600)) ? "UNKNOWN"
                : recent.failureCategory() == null ? "AVAILABLE" : "DEGRADED";
        return new AssistantResponses.Health(model.configured(), model.modelId(), status,
                status.equals("DEGRADED") ? recent.failureCategory() : null,
                checkpoints.healthy() ? "AVAILABLE" : "UNAVAILABLE", now, lastCall, from,
                runs.counts(utc(from), utc(now)),
                feedback.counts(utc(from), utc(now)).stream().map(AssistantResponses.FeedbackSummary::from).toList());
    }

    private Knowledge requireKnowledge(Knowledge row) {
        if (row == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND);
        }
        return row;
    }

    private void validateRange(Instant from, Instant to) {
        if (from != null && to != null && !from.isBefore(to)) {
            throw new BusinessException(ErrorCode.INVALID_REQUEST);
        }
    }

    private LocalDateTime utc(Instant value) {
        return value == null ? null : LocalDateTime.ofInstant(value, ZoneOffset.UTC);
    }

    public record KnowledgeView(String id, String category, String question, String answer, String keywords, boolean enabled,
                                Instant updatedAt) {
        static KnowledgeView from(Knowledge row) {
            return new KnowledgeView(Long.toString(row.id()), row.category(), row.question(), row.answer(), row.keywords(),
                    row.enabled(), row.updatedAt().toInstant(ZoneOffset.UTC));
        }
    }
}
