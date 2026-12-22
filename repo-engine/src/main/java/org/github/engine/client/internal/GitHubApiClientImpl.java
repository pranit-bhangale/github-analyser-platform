package org.github.engine.client.internal;

import org.github.engine.client.api.GitHubApiClient;
import org.github.engine.client.api.GitHubRepoPage;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Thread-safe GitHub REST & GraphQL client.
 *
 * <p>Builds one immutable {@link RestClient} instance and attaches the caller's bearer token
 * per request so concurrent users never share or leak {@code Authorization} headers.
 */
@Service
public class GitHubApiClientImpl implements GitHubApiClient {

    public static final String API_BASE_URL = "https://api.github.com";

    private static final int MAX_PAGE_SIZE = 100;
    private static final String API_VERSION = "2022-11-28";
    private static final String USER_AGENT = "RepoPilot";
    private static final String SHA_MEDIA_TYPE = "application/vnd.github.sha";

    private static final String VIEWER_REPOS_QUERY = """
            query ViewerRepos($first: Int!, $after: String) {
              viewer {
                repositories(
                  first: $first
                  after: $after
                  affiliations: [OWNER, COLLABORATOR, ORGANIZATION_MEMBER]
                  orderBy: { field: PUSHED_AT, direction: DESC }
                ) {
                  totalCount
                  pageInfo {
                    hasNextPage
                    endCursor
                  }
                  nodes {
                    databaseId
                    name
                    nameWithOwner
                    owner { login }
                    description
                    url
                    isPrivate
                    isFork
                    isArchived
                    visibility
                    primaryLanguage { name }
                    stargazerCount
                    forkCount
                    diskUsage
                    pushedAt
                    updatedAt
                    defaultBranchRef {
                      name
                      target { oid }
                    }
                  }
                }
              }
            }
            """;

    private static final ParameterizedTypeReference<List<Map<String, Object>>> REPOSITORY_LIST_RESPONSE =
            new ParameterizedTypeReference<>() {
            };
    private static final ParameterizedTypeReference<Map<String, Object>> GITHUB_OBJECT_RESPONSE =
            new ParameterizedTypeReference<>() {
            };

    private final RestClient restClient;

    public GitHubApiClientImpl(final RestClient.Builder restClientBuilder) {
        Objects.requireNonNull(restClientBuilder, "restClientBuilder must not be null");
        this.restClient = restClientBuilder.clone()
                .baseUrl(API_BASE_URL)
                .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
                .defaultHeader("X-GitHub-Api-Version", API_VERSION)
                .defaultHeader(HttpHeaders.USER_AGENT, USER_AGENT)
                .build();
    }

    @Override
    public GitHubRepoPage fetchUserReposPage(final String accessToken, final String cursor, final int pageSize) {
        requireToken(accessToken);
        final int clampedSize = Math.clamp(pageSize, 1, MAX_PAGE_SIZE);
        final Map<String, Object> variables = new HashMap<>();
        variables.put("first", clampedSize);
        if (cursor != null && !cursor.isBlank()) variables.put("after", cursor);
        final Map<String, Object> body = Map.of(
                "query", VIEWER_REPOS_QUERY,
                "variables", variables
        );
        final Map<String, Object> response = restClient.post()
                .uri("/graphql")
                .contentType(MediaType.APPLICATION_JSON)
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                .body(body)
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> GitHubErrorMapper.throwForHttpError(res.getStatusCode(), res.getHeaders()))
                .body(GITHUB_OBJECT_RESPONSE);
        if (response == null) {
            return GitHubRepoPage.builder()
                    .repositories(List.of())
                    .hasNextPage(false)
                    .totalCount(0)
                    .build();
        }
        GitHubErrorMapper.checkGraphQlErrors(response);
        return GitHubGraphQlResponseParser.parseRepoPage(response);
    }

    @Override
    public String getBranchCommitSha(final String accessToken, final String owner, final String repo, final String branch) {
        requireToken(accessToken);
        final String trimmedBranch = Objects.requireNonNull(branch, "branch must not be null").trim();
        final boolean[] missing = new boolean[1];
        final String response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/repos/{owner}/{repo}/commits/{branch}")
                        .build(owner, repo, trimmedBranch))
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                .header(HttpHeaders.ACCEPT, SHA_MEDIA_TYPE)
                .retrieve()
                .onStatus(status -> status.value() == 404
                                || status.value() == 409
                                || status.value() == 422,
                        (_, _) -> missing[0] = true)
                .onStatus(HttpStatusCode::isError, (_, res) -> GitHubErrorMapper
                        .throwForHttpError(res.getStatusCode(), res.getHeaders()))
                .body(String.class);
        if (missing[0] || response == null || response.isBlank()) return null;
        return response.trim();
    }

    @Override
    public List<Map<String, Object>> listUserRepos(final String accessToken) {
        requireToken(accessToken);
        final List<Map<String, Object>> allRepositories = new ArrayList<>();
        int page = 1;
        while (true) {
            final int currentPage = page;
            final List<Map<String, Object>> repositories = restClient.get()
                    .uri(uriBuilder -> uriBuilder
                            .path("/user/repos")
                            .queryParam("affiliation", "owner,collaborator,organization_member")
                            .queryParam("sort", "pushed")
                            .queryParam("per_page", MAX_PAGE_SIZE)
                            .queryParam("page", currentPage)
                            .build())
                    .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                    .retrieve()
                    .onStatus(HttpStatusCode::isError, (req, res) -> GitHubErrorMapper.throwForHttpError(res.getStatusCode(), res.getHeaders()))
                    .body(REPOSITORY_LIST_RESPONSE);
            if (repositories == null || repositories.isEmpty()) break;
            allRepositories.addAll(repositories);
            if (repositories.size() < MAX_PAGE_SIZE) break;
            page++;
        }
        return allRepositories;
    }

    @Override
    public Map<String, Object> getRepoTree(final String accessToken, final String owner, final String repo, final String branch) {
        requireToken(accessToken);
        return restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/repos/{owner}/{repo}/git/trees/{branch}")
                        .queryParam("recursive", 1)
                        .build(owner, repo, branch))
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> GitHubErrorMapper.throwForHttpError(res.getStatusCode(), res.getHeaders()))
                .body(GITHUB_OBJECT_RESPONSE);
    }

    @Override
    public String getFileContent(final String accessToken, final String owner, final String repo, final String path) {
        requireToken(accessToken);
        final String[] segments = splitPathSegments(path);
        final Map<String, Object> response = restClient.get()
                .uri(uriBuilder -> uriBuilder
                        .path("/repos/{owner}/{repo}/contents")
                        .pathSegment(segments)
                        .build(owner, repo))
                .header(HttpHeaders.AUTHORIZATION, bearer(accessToken))
                .retrieve()
                .onStatus(HttpStatusCode::isError, (req, res) -> GitHubErrorMapper.throwForHttpError(res.getStatusCode(), res.getHeaders()))
                .body(GITHUB_OBJECT_RESPONSE);
        if (response == null) return null;
        final Object encoding = response.get("encoding");
        final Object content = response.get("content");
        if (content == null) return null;
        if ("base64".equalsIgnoreCase(String.valueOf(encoding))) {
            final String encodedContent = String.valueOf(content).replaceAll("\\s", "");
            final byte[] decodedContent = Base64.getDecoder().decode(encodedContent);
            return new String(decodedContent, StandardCharsets.UTF_8);
        }
        return String.valueOf(content);
    }

    private static String[] splitPathSegments(final String path) {
        if (path == null || path.isBlank()) throw new IllegalArgumentException("path must not be blank");
        final String normalized = path.startsWith("/") ? path.substring(1) : path;
        return normalized.split("/");
    }

    private static void requireToken(final String accessToken) {
        if (accessToken == null || accessToken.isBlank()) {
            throw new IllegalArgumentException("GitHub access token must not be blank");
        }
    }

    private static String bearer(final String accessToken) {
        return "Bearer " + accessToken;
    }
}
