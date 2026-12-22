package org.github.engine.client.internal;

import org.github.engine.client.api.GitHubApiException;
import org.github.engine.client.api.GitHubRepoPage;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubApiClientImplTest {

    @Test
    void fetchUserReposPageParsesBranchShaAndEmptyRepo() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final GitHubApiClientImpl client = new GitHubApiClientImpl(builder);

        final String json = """
                {
                  "data": {
                    "viewer": {
                      "repositories": {
                        "totalCount": 2,
                        "pageInfo": { "hasNextPage": true, "endCursor": "cursor-1" },
                        "nodes": [
                          {
                            "databaseId": 101,
                            "name": "repo-engine",
                            "nameWithOwner": "octo/repo-engine",
                            "owner": { "login": "octo" },
                            "description": "Analyzer backend",
                            "url": "https://github.com/octo/repo-engine",
                            "isPrivate": false,
                            "isFork": false,
                            "isArchived": false,
                            "visibility": "PUBLIC",
                            "primaryLanguage": { "name": "Java" },
                            "stargazerCount": 12,
                            "forkCount": 3,
                            "diskUsage": 2048,
                            "pushedAt": "2026-12-20T10:00:00Z",
                            "updatedAt": "2026-12-20T11:00:00Z",
                            "defaultBranchRef": {
                              "name": "main",
                              "target": { "oid": "abcdef1234567890abcdef1234567890abcdef12" }
                            }
                          },
                          {
                            "databaseId": 102,
                            "name": "empty-repo",
                            "nameWithOwner": "octo/empty-repo",
                            "owner": { "login": "octo" },
                            "url": "https://github.com/octo/empty-repo",
                            "isPrivate": true,
                            "isFork": false,
                            "isArchived": false,
                            "visibility": "PRIVATE",
                            "stargazerCount": 0,
                            "forkCount": 0,
                            "diskUsage": 0,
                            "defaultBranchRef": null
                          }
                        ]
                      }
                    }
                  }
                }
                """;

        server.expect(requestTo("https://api.github.com/graphql"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer token-user-1"))
                .andRespond(withSuccess(json, MediaType.APPLICATION_JSON));

        final GitHubRepoPage page = client.fetchUserReposPage("token-user-1", null, 25);

        assertThat(page.totalCount()).isEqualTo(2);
        assertThat(page.hasNextPage()).isTrue();
        assertThat(page.endCursor()).isEqualTo("cursor-1");
        assertThat(page.repositories()).hasSize(2);

        final var first = page.repositories().getFirst();
        assertThat(first.githubRepoId()).isEqualTo(101L);
        assertThat(first.defaultBranch()).isEqualTo("main");
        assertThat(first.headCommitSha()).isEqualTo("abcdef1234567890abcdef1234567890abcdef12");
        assertThat(first.primaryLanguage()).isEqualTo("Java");

        final var second = page.repositories().get(1);
        assertThat(second.defaultBranch()).isNull();
        assertThat(second.headCommitSha()).isNull();
        assertThat(second.isPrivate()).isTrue();

        server.verify();
    }

    @Test
    void attachesPerRequestAuthorizationHeaderWithoutCrossUserLeakage() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final GitHubApiClientImpl client = new GitHubApiClientImpl(builder);

        server.expect(requestTo("https://api.github.com/repos/alice/one/commits/main"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer alice-token"))
                .andExpect(header(HttpHeaders.ACCEPT, "application/vnd.github.sha"))
                .andRespond(withSuccess("1111111111111111111111111111111111111111", MediaType.TEXT_PLAIN));

        server.expect(requestTo("https://api.github.com/repos/bob/two/commits/main"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer bob-token"))
                .andExpect(header(HttpHeaders.ACCEPT, "application/vnd.github.sha"))
                .andRespond(withStatus(HttpStatus.CONFLICT));

        assertThat(client.getBranchCommitSha("alice-token", "alice", "one", "main"))
                .isEqualTo("1111111111111111111111111111111111111111");
        assertThat(client.getBranchCommitSha("bob-token", "bob", "two", "main"))
                .isNull();

        server.verify();
    }

    @Test
    void getFileContentExpandsNestedPathSegmentsAndDecodesBase64() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final GitHubApiClientImpl client = new GitHubApiClientImpl(builder);

        final String encoded = Base64.getEncoder().encodeToString("hello world".getBytes(StandardCharsets.UTF_8));
        server.expect(requestTo("https://api.github.com/repos/octo/demo/contents/src/main/App.java"))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer tok"))
                .andRespond(withSuccess("""
                        {"encoding":"base64","content":"%s"}
                        """.formatted(encoded), MediaType.APPLICATION_JSON));

        assertThat(client.getFileContent("tok", "octo", "demo", "src/main/App.java"))
                .isEqualTo("hello world");
        server.verify();
    }

    @Test
    void mapsRateLimitErrorToGitHubApiException() {
        final RestClient.Builder builder = RestClient.builder();
        final MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        final GitHubApiClientImpl client = new GitHubApiClientImpl(builder);

        final HttpHeaders headers = new HttpHeaders();
        headers.add("X-RateLimit-Remaining", "0");
        headers.add("X-RateLimit-Reset", "1800000000");

        server.expect(requestTo("https://api.github.com/graphql"))
                .andRespond(withStatus(HttpStatus.FORBIDDEN).headers(headers));

        assertThatThrownBy(() -> client.fetchUserReposPage("tok", null, 25))
                .isInstanceOf(GitHubApiException.class)
                .satisfies(ex -> {
                    final var apiEx = (GitHubApiException) ex;
                    assertThat(apiEx.isRateLimited()).isTrue();
                    assertThat(apiEx.statusCode()).isEqualTo(403);
                    assertThat(apiEx.rateLimitResetAt()).isNotNull();
                });

        server.verify();
    }
}
