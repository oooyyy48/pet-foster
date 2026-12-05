package com.pawneighbors.foster.assistant.service;

import com.pawneighbors.foster.account.service.AccountIdentityService;
import com.pawneighbors.foster.assistant.dto.AssistantRequests.Chat;
import com.pawneighbors.foster.assistant.dto.AssistantResponses;
import com.pawneighbors.foster.assistant.graph.AssistantGraph;
import com.pawneighbors.foster.assistant.mapper.AssistantMessageMapper;
import com.pawneighbors.foster.assistant.mapper.AssistantRunMapper;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Failure;
import com.pawneighbors.foster.assistant.model.AssistantTypes.Run;
import com.pawneighbors.foster.assistant.model.AssistantTypes.RunStatus;
import com.pawneighbors.foster.security.principal.CurrentActor;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Service;

@Service
public class AssistantChatService {
    private final AssistantSessions sessions;
    private final AssistantGraph graph;
    private final AssistantRunMapper runs;
    private final AssistantMessageMapper messages;
    private final AccountIdentityService accounts;
    private final Set<Long> executing = ConcurrentHashMap.newKeySet();

    public AssistantChatService(AssistantSessions sessions, AssistantGraph graph, AssistantRunMapper runs,
                                AssistantMessageMapper messages, AccountIdentityService accounts) {
        this.sessions = sessions;
        this.graph = graph;
        this.runs = runs;
        this.messages = messages;
        this.accounts = accounts;
    }

    public AssistantResponses.Chat chat(CurrentActor actor, Chat request) {
        var start = sessions.start(actor, request);
        var run = start.run();
        if (!start.created() || !executing.add(run.id())) {
            return sessions.response(run);
        }
        try {
            return sessions.finish(run, graph.execute(run, actor, request.message(), request.orderId(), request.category(), false));
        } finally {
            executing.remove(run.id());
        }
    }

    public void recover(Run candidate) {
        if (!executing.add(candidate.id())) {
            return;
        }
        try {
            var run = runs.find(candidate.id());
            if (run == null || run.status() != RunStatus.RUNNING) {
                return;
            }
            var actor = accounts.findActiveActor(sessions.find(run.conversationId()).customerAccountId());
            String message = messages.content(run.id(), "USER");
            var result = actor == null || message == null ? graph.fallback(run, Failure.RECOVERY_UNAVAILABLE)
                    : graph.execute(run, actor, message, null, null, true);
            sessions.finish(run, result);
        } finally {
            executing.remove(candidate.id());
        }
    }
}
