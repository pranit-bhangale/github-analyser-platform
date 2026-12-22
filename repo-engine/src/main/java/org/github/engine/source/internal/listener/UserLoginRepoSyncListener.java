package org.github.engine.source.internal.listener;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.github.engine.auth.api.UserAuthenticatedEvent;
import org.github.engine.source.application.service.RepoSyncService;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Triggers a non-blocking, single-flight GitHub repository sync immediately after OAuth2 login.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class UserLoginRepoSyncListener {

    private final RepoSyncService syncService;

    @EventListener
    public void onUserAuthenticated(final UserAuthenticatedEvent event) {
        log.debug("Received UserAuthenticatedEvent for userId: {}", event.userId());
        syncService.triggerAsyncSync(event.userId(), "github-login");
    }
}
