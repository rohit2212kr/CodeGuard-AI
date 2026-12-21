package com.codeguard.service;

import com.codeguard.config.WebClientConfig;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GitHubApiServiceTest {

    @Test
    void fetchPullRequestDiffCallsExpectedUriAndHeadersWithoutToken() {
        AtomicReference<ClientRequest> captured = new AtomicReference<>();
        ExchangeFunction exchange = request -> {
            captured.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK)
                    .body("diff --git a/Test.java b/Test.java\n+ok\n")
                    .build());
        };

        WebClient webClient = new WebClientConfig().githubWebClient(
                WebClient.builder().exchangeFunction(exchange),
                "https://api.github.com",
                ""
        );

        String diff = new GitHubApiService(webClient).fetchPullRequestDiff("octocat/codeguard", 42);

        assertThat(diff).isEqualTo("diff --git a/Test.java b/Test.java\n+ok\n");
        ClientRequest request = captured.get();
        assertThat(request.method()).isEqualTo(HttpMethod.GET);
        assertThat(request.url().toString()).isEqualTo("https://api.github.com/repos/octocat/codeguard/pulls/42");
        assertThat(request.headers().getFirst(HttpHeaders.USER_AGENT)).isEqualTo("CodeGuard-AI");
        assertThat(request.headers().getFirst(HttpHeaders.ACCEPT)).isEqualTo("application/vnd.github.v3.diff");
        assertThat(request.headers().containsKey(HttpHeaders.AUTHORIZATION)).isFalse();
    }

    @Test
    void webClientAddsBearerTokenWhenConfigured() {
        AtomicReference<ClientRequest> captured = new AtomicReference<>();
        ExchangeFunction exchange = request -> {
            captured.set(request);
            return Mono.just(ClientResponse.create(HttpStatus.OK).body("").build());
        };

        WebClient webClient = new WebClientConfig().githubWebClient(
                WebClient.builder().exchangeFunction(exchange),
                "https://api.github.com",
                "ghp_secret_token"
        );

        new GitHubApiService(webClient).fetchPullRequestDiff("octocat/codeguard", 7);

        assertThat(captured.get().headers().getFirst(HttpHeaders.AUTHORIZATION))
                .isEqualTo("Bearer ghp_secret_token");
    }

    @Test
    void fetchPullRequestDiffRejectsInvalidRepoName() {
        WebClient webClient = WebClient.builder().baseUrl("https://api.github.com").build();
        GitHubApiService service = new GitHubApiService(webClient);

        assertThatThrownBy(() -> service.fetchPullRequestDiff("invalid-repo-name", 1))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
