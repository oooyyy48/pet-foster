package com.pawneighbors.foster.assistant.job;

import com.pawneighbors.foster.assistant.checkpoint.AssistantCheckpoints;
import com.pawneighbors.foster.assistant.client.AssistantProperties;
import com.pawneighbors.foster.assistant.mapper.AssistantRunMapper;
import com.pawneighbors.foster.assistant.service.AssistantChatService;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "foster.assistant.maintenance-enabled", matchIfMissing = true)
public class AssistantMaintenanceJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(AssistantMaintenanceJob.class);
    private final AssistantRunMapper runs;
    private final AssistantChatService chat;
    private final AssistantCheckpoints checkpoints;
    private final AssistantProperties properties;
    private final Clock clock;

    public AssistantMaintenanceJob(AssistantRunMapper runs, AssistantChatService chat, AssistantCheckpoints checkpoints,
                                   AssistantProperties properties, Clock clock) {
        this.runs = runs;
        this.chat = chat;
        this.checkpoints = checkpoints;
        this.properties = properties;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${foster.assistant.maintenance-delay:PT30S}",
            initialDelayString = "${foster.assistant.maintenance-delay:PT30S}")
    public void maintain() {
        var now = clock.instant();
        for (var run : runs.interrupted(LocalDateTime.ofInstant(now.minusSeconds(45), ZoneOffset.UTC))) {
            try {
                chat.recover(run);
            } catch (RuntimeException failure) {
                LOGGER.warn("Assistant recovery deferred for run {}", run.id());
            }
        }
        Duration retention = properties.checkpointRetention();
        if (!retention.isNegative() && checkpoints.healthy()) {
            checkpoints.purgeClosed(now.minus(retention));
        }
    }
}
