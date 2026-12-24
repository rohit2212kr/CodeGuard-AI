package com.codeguard.service;

import com.codeguard.config.WebClientConfig;
import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.reactive.ClientHttpConnector;
import org.springframework.http.client.reactive.ClientHttpRequest;
import org.springframework.http.client.reactive.ClientHttpRequestDecorator;
import org.springframework.http.client.reactive.ClientHttpResponse;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class GitHubReviewPosterServiceTest {

    private static final String REPO = "octocat/codeguard";
    private static final int PR_NUMBER = 42;
    private static final String SHA = "sha-abc-123";

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void skipsPostingGracefullyWhenGitHubTokenIsBlank() {
        ExchangeFunction failIfCalled = req -> Mono.error(new AssertionError("Should not call GitHub API"));
        WebClient client = WebClient.builder().exchangeFunction(failIfCalled).build();

        GitHubReviewPosterService poster = new GitHubReviewPosterService(client, "");

        assertThatCode(() -> poster.postReview(REPO, PR_NUMBER, SHA, null, new ReviewSummary(0, 0, PrStatus.PASSED)))
                .doesNotThrowAnyException();
    }

    @Test
    void usesOAuthTokenWhenStaticGitHubTokenIsBlank() throws Exception {
        CapturingConnector connector = new CapturingConnector(List.of(HttpStatus.OK));
        WebClient client = new WebClientConfig().githubWebClient(
                WebClient.builder().clientConnector(connector),
                "https://api.github.com",
                ""
        );

        new GitHubReviewPosterService(client, "")
                .postReview(REPO, PR_NUMBER, SHA, "gho_oauth_user_token", new ReviewSummary(0, 0, PrStatus.PASSED));

        assertThat(connector.authHeaders).containsExactly("Bearer gho_oauth_user_token");
        assertThat(objectMapper.readTree(connector.bodies.get(0)).get("event").asText()).isEqualTo("COMMENT");
    }

    @Test
    void postsRequestChangesReviewWithMarkdownSummary() throws Exception {
        CapturingConnector connector = new CapturingConnector(List.of(HttpStatus.OK));
        WebClient client = githubClient(connector);

        ReviewFindingDto finding = new ReviewFindingDto(
                "src/Auth.java",
                14,
                FindingCategory.SECURITY,
                RuleSeverity.CRITICAL,
                FindingSource.REGEX,
                "Hardcoded AWS key",
                "Move to env var"
        );
        ReviewSummary summary = new ReviewSummary(1, 40, PrStatus.CHANGES_REQUESTED, List.of(finding));

        new GitHubReviewPosterService(client, "ghp_test_token").postReview(REPO, PR_NUMBER, SHA, null, summary);

        assertThat(connector.methods).containsExactly(HttpMethod.POST);
        assertThat(connector.uris.get(0).toString())
                .isEqualTo("https://api.github.com/repos/octocat/codeguard/pulls/42/reviews");

        JsonNode json = objectMapper.readTree(connector.bodies.get(0));
        assertThat(json.get("commit_id").asText()).isEqualTo(SHA);
        assertThat(json.get("event").asText()).isEqualTo("REQUEST_CHANGES");
        assertThat(json.get("body").asText())
                .contains("40/100")
                .contains("CHANGES_REQUESTED")
                .contains("CRITICAL: 1")
                .contains("src/Auth.java:14")
                .contains("Move to env var");
    }

    @Test
    void postsCommentEventWhenStatusIsPassed() throws Exception {
        CapturingConnector connector = new CapturingConnector(List.of(HttpStatus.OK));
        WebClient client = githubClient(connector);
        ReviewSummary summary = new ReviewSummary(0, 0, PrStatus.PASSED, List.of());

        new GitHubReviewPosterService(client, "ghp_test_token").postReview(REPO, PR_NUMBER, SHA, null, summary);

        JsonNode json = objectMapper.readTree(connector.bodies.get(0));
        assertThat(json.get("event").asText()).isEqualTo("COMMENT");
        assertThat(json.get("body").asText()).contains("PASSED").contains("0/100");
    }

    @Test
    void swallowsGitHubApiErrorsWithoutThrowing() {
        CapturingConnector connector = new CapturingConnector(List.of(HttpStatus.UNPROCESSABLE_ENTITY));
        GitHubReviewPosterService poster = new GitHubReviewPosterService(githubClient(connector), "ghp_test_token");

        assertThatCode(() -> poster.postReview(REPO, PR_NUMBER, SHA, null, new ReviewSummary(0, 0, PrStatus.PASSED)))
                .doesNotThrowAnyException();

        assertThat(connector.bodies).hasSize(1);
    }

    @Test
    void retriesWithCommentEventWhenRequestChangesReturns422OnSelfPr() throws Exception {
        CapturingConnector connector = new CapturingConnector(
                List.of(HttpStatus.UNPROCESSABLE_ENTITY, HttpStatus.OK),
                List.of("{\"message\":\"Can not request changes on your own pull request\"}", "{}")
        );

        ReviewFindingDto finding = new ReviewFindingDto(
                "src/App.java",
                8,
                FindingCategory.SECURITY,
                RuleSeverity.HIGH,
                FindingSource.REGEX,
                "Hardcoded secret",
                "Use env var"
        );
        ReviewSummary summary = new ReviewSummary(1, 25, PrStatus.CHANGES_REQUESTED, List.of(finding));

        assertThatCode(() -> new GitHubReviewPosterService(githubClient(connector), "ghp_test_token")
                .postReview(REPO, PR_NUMBER, SHA, null, summary))
                .doesNotThrowAnyException();

        assertThat(connector.bodies).hasSize(2);
        assertThat(objectMapper.readTree(connector.bodies.get(0)).get("event").asText()).isEqualTo("REQUEST_CHANGES");
        assertThat(objectMapper.readTree(connector.bodies.get(1)).get("event").asText()).isEqualTo("COMMENT");
        assertThat(objectMapper.readTree(connector.bodies.get(1)).get("body").asText()).contains("src/App.java:8");
    }

    @Test
    void swallowsFallbackCommentFailureWhenBothAttemptsReturn422() {
        CapturingConnector connector = new CapturingConnector(
                List.of(HttpStatus.UNPROCESSABLE_ENTITY, HttpStatus.UNPROCESSABLE_ENTITY)
        );
        ReviewSummary summary = new ReviewSummary(1, 25, PrStatus.CHANGES_REQUESTED, List.of());

        assertThatCode(() -> new GitHubReviewPosterService(githubClient(connector), "ghp_test_token")
                .postReview(REPO, PR_NUMBER, SHA, null, summary))
                .doesNotThrowAnyException();

        assertThat(connector.bodies).hasSize(2);
    }

    private WebClient githubClient(ClientHttpConnector connector) {
        return new WebClientConfig().githubWebClient(
                WebClient.builder().clientConnector(connector),
                "https://api.github.com",
                "ghp_test_token"
        );
    }

    private static final class CapturingConnector implements ClientHttpConnector {
        private final List<URI> uris = new ArrayList<>();
        private final List<HttpMethod> methods = new ArrayList<>();
        private final List<String> bodies = new ArrayList<>();
        private final List<String> authHeaders = new ArrayList<>();
        private final List<HttpStatus> statuses;
        private final List<String> responseBodies;

        private CapturingConnector(List<HttpStatus> statuses) {
            this(statuses, List.of("{}"));
        }

        private CapturingConnector(List<HttpStatus> statuses, List<String> responseBodies) {
            this.statuses = statuses;
            this.responseBodies = responseBodies;
        }

        @Override
        public Mono<ClientHttpResponse> connect(
                HttpMethod method,
                URI uri,
                Function<? super ClientHttpRequest, Mono<Void>> requestCallback
        ) {
            methods.add(method);
            uris.add(uri);
            MockClientHttpRequest mockRequest = new MockClientHttpRequest(method, uri);
            ClientHttpRequestDecorator decorator = new ClientHttpRequestDecorator(mockRequest) {
                @Override
                public Mono<Void> writeWith(org.reactivestreams.Publisher<? extends DataBuffer> body) {
                    authHeaders.add(getHeaders().getFirst(HttpHeaders.AUTHORIZATION));
                    return DataBufferUtils.join(body)
                            .doOnNext(buf -> {
                                byte[] bytes = new byte[buf.readableByteCount()];
                                buf.read(bytes);
                                DataBufferUtils.release(buf);
                                bodies.add(new String(bytes, StandardCharsets.UTF_8));
                            })
                            .then();
                }
            };
            return requestCallback.apply(decorator)
                    .then(Mono.fromSupplier(() -> {
                        int index = Math.max(0, Math.min(bodies.size() - 1, statuses.size() - 1));
                        MockClientHttpResponse response = new MockClientHttpResponse(statuses.get(index));
                        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, "application/json");
                        String json = responseBodies.get(Math.min(index, responseBodies.size() - 1));
                        DataBuffer buf = new DefaultDataBufferFactory().wrap(json.getBytes(StandardCharsets.UTF_8));
                        response.setBody(Mono.just(buf));
                        return response;
                    }));
        }
    }
}
