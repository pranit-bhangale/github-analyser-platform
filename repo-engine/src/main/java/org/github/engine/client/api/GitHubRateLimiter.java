package org.github.engine.client.api;

@FunctionalInterface
public interface GitHubRateLimiter {

    void pause();
}
