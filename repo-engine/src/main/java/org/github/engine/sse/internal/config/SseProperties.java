package org.github.engine.sse.internal.config;

import org.github.engine.sse.internal.engine.SseEngine;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import java.time.Duration;

@ConfigurationProperties("sse")
public record SseProperties(
        @DefaultValue("1000") int maxConnection,
        @DefaultValue("256") int queueCapacity,
        @DefaultValue("15000") long heartbeatInterval,
        @DefaultValue("30m") Duration maxDuration,
        @DefaultValue("buffered") SseEngine.Delivery defaultMode
) {
    public SseProperties {
        if (maxConnection < 1 || queueCapacity < 1 || heartbeatInterval < 1
                || maxDuration == null || !maxDuration.isPositive()
                || defaultMode == null) {
            throw new IllegalArgumentException("sse.* values must be positive and non-null");
        }
    }
}
