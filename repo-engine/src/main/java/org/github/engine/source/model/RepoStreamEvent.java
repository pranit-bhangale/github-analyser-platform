package org.github.engine.source.model;

import lombok.Builder;

/**
 * Internal event envelope converted to SSE frames by the controller.
 */
@Builder
public record RepoStreamEvent(
        String id,
        String name,
        String jsonPayload
) {
    public static final RepoStreamEvent END_OF_SYNC = RepoStreamEvent.builder()
            .id("")
            .name("__end__")
            .jsonPayload("")
            .build();

    public boolean isEndSentinel() {
        return this == END_OF_SYNC || "__end__".equals(this.name);
    }
}
