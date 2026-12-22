package org.github.engine.client.api;

import java.util.List;
import java.util.Map;

public interface GitHubApiClient {

    /**
     * Fetches a single cursor-paginated page of repositories the authenticated user can access,
     * including each repository's default branch name and HEAD commit SHA in one GraphQL call.
     */
    GitHubRepoPage fetchUserReposPage(String accessToken, String cursor, int pageSize);

    /**
     * Fetches only the latest commit SHA for a specific branch (40-byte {@code application/vnd.github.sha} response).
     * Returns {@code null} if the repository is empty (409) or the branch does not exist (404).
     */
    String getBranchCommitSha(String accessToken, String owner, String repo, String branch);

    List<Map<String, Object>> listUserRepos(String accessToken);

    Map<String, Object> getRepoTree(String accessToken, String owner, String repo, String branch);

    String getFileContent(String accessToken, String owner, String repo, String path);
}
