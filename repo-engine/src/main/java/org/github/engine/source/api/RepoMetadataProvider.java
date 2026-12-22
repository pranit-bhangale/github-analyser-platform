package org.github.engine.source.api;

import java.util.List;
import java.util.UUID;

/**
 * Public read port for downstream modules needing a user's synced repositories.
 */
public interface RepoMetadataProvider {

    List<RepoSummary> listUserRepositories(UUID userId);
}
