package com.pawneighbors.foster.media.job;

import com.pawneighbors.foster.media.mapper.MediaFileMapper;
import com.pawneighbors.foster.media.service.MediaService;
import java.io.IOException;
import java.time.Duration;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;

@Component
@ConditionalOnProperty(name = "foster.media.cleanup-enabled", havingValue = "true", matchIfMissing = true)
public class MediaCleanupJob {
    private static final Logger LOGGER = LoggerFactory.getLogger(MediaCleanupJob.class);
    private final MediaFileMapper files;
    private final MediaService media;
    private final TransactionTemplate transactions;
    private final long ttlSeconds;

    public MediaCleanupJob(MediaFileMapper files, MediaService media, TransactionTemplate transactions,
                           @Value("${foster.media.unbound-ttl:PT24H}") Duration ttl) {
        if (ttl.getSeconds() < 60) {
            throw new IllegalArgumentException("Media cleanup TTL must be at least one minute");
        }
        this.files = files;
        this.media = media;
        this.transactions = transactions;
        this.ttlSeconds = ttl.getSeconds();
    }

    @Scheduled(fixedDelayString = "${foster.media.cleanup-delay:PT10M}",
            initialDelayString = "${foster.media.cleanup-delay:PT10M}")
    public void scan() {
        for (long id : files.cleanupCandidates(ttlSeconds)) {
            try {
                var file = transactions.execute(status -> {
                    var candidate = files.lockForCleanup(id, ttlSeconds);
                    if (candidate == null || !files.isUnbound(id)) {
                        return null;
                    }
                    files.markDeleting(id);
                    return candidate;
                });
                if (file != null) {
                    media.deleteStoredFile(file);
                    files.deletePending(id);
                }
            } catch (IOException | RuntimeException failure) {
                LOGGER.warn("Media cleanup failed for {} ({})", id, failure.getClass().getSimpleName());
            }
        }
    }
}
