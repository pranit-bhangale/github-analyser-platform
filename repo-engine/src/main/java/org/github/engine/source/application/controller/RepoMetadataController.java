package org.github.engine.source.application.controller;

import lombok.RequiredArgsConstructor;
import org.github.engine.auth.api.CurrentUser;
import org.github.engine.auth.api.CurrentUserProvider;
import org.github.engine.shared.exception.UnauthorizedException;
import org.github.engine.source.api.RepoMetadataProvider;
import org.github.engine.source.api.RepoSummary;
import org.github.engine.source.application.service.RepoSyncService;
import org.github.engine.source.model.RepoSyncStatusResponse;
import org.github.engine.sse.api.SseStreamer;
import org.github.engine.sse.api.StreamLog;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/repos")
@RequiredArgsConstructor
public class RepoMetadataController {

    private final CurrentUserProvider currentUserProvider;
    private final RepoMetadataProvider metadataProvider;
    private final RepoSyncService syncService;
    private final SseStreamer sseStreamer;

    @GetMapping
    public ResponseEntity<List<RepoSummary>> listRepos() {
        final UUID userId = requireUserId();
        return ResponseEntity.ok(metadataProvider.listUserRepositories(userId));
    }

    @GetMapping("/sync/status")
    public ResponseEntity<RepoSyncStatusResponse> syncStatus() {
        final UUID userId = requireUserId();
        return ResponseEntity.ok(syncService.status(userId));
    }

    @PostMapping("/sync")
    public ResponseEntity<RepoSyncStatusResponse> triggerSync() {
        final UUID userId = requireUserId();
        return ResponseEntity.accepted().body(syncService.triggerAsyncSync(userId, "manual-api"));
    }

    @StreamLog("repo-metadata-stream")
    @GetMapping(path = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public ResponseEntity<SseEmitter> streamRepos(
            @RequestParam(name = "refresh", defaultValue = "false") final boolean refresh
    ) {
        final UUID userId = requireUserId();
        return sseStreamer.stream(
                () -> syncService.openStream(userId, refresh),
                event -> SseEmitter.event()
                        .id(event.id())
                        .name(event.name())
                        .data(event.jsonPayload(), MediaType.APPLICATION_JSON)
        );
    }

    private UUID requireUserId() {
        return currentUserProvider.getCurrentUser()
                .map(CurrentUser::id)
                .orElseThrow(() -> new UnauthorizedException("Authentication is required."));
    }
}
