package org.github.engine.source.internal.sync;

import org.github.engine.client.api.GitHubApiException;
import org.springframework.stereotype.Component;

/**
 * Maps internal sync exceptions to safe, user-facing status messages without leaking credentials.
 */
@Component
class RepoSyncErrorTranslator {

    String toUserMessage(final Throwable error) {
        if (error instanceof GitHubApiException apiEx) {
            if (apiEx.isUnauthorized()) {
                return "GitHub token expired or revoked. Please sign in again.";
            }
            if (apiEx.isRateLimited()) {
                return "GitHub API rate limit reached. Please retry shortly.";
            }
            return "Unable to fetch repositories from GitHub right now.";
        }
        return "Repository sync failed unexpectedly. Please retry.";
    }
}
