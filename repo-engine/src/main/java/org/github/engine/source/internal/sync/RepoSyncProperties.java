package org.github.engine.source.internal.sync;

import lombok.Builder;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

@Builder
@ConfigurationProperties(prefix = "app.source.sync")
public record RepoSyncProperties(
        int pageSize,
        Duration staleAfter,
        int maxRepos,
        int subscriberQueueCapacity,
        Duration streamEmitDelay
) {
    public RepoSyncProperties {
        pageSize = pageSize <= 0 ? 25 : Math.min(pageSize, 100);
        staleAfter = staleAfter == null || staleAfter.isNegative() ? Duration.ofMinutes(5) : staleAfter;
        maxRepos = maxRepos <= 0 ? 1000 : maxRepos;
        subscriberQueueCapacity = subscriberQueueCapacity <= 0 ? 256 : subscriberQueueCapacity;
        streamEmitDelay = streamEmitDelay == null || streamEmitDelay.isNegative() ? Duration.ofSeconds(1) : streamEmitDelay;
    }
}
