package com.codeguard.service;

import com.codeguard.config.WebClientConfig;
import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.Repository;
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
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;

class GitHubReviewPosterServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void skipsPostingGracefullyWhenGitHubTokenIsBlank() {
        ExchangeFunction failIfCalled = req -> Mono.error(new AssertionError("Should not call GitHub API"));
        WebClient client = WebClient.builder().exchangeFunction(failIfCalled).build();

        GitHubReviewPosterService poster = new GitHubReviewPosterService(client, "");

        assertThatCode(() -> poster.postReview(samplePullRequest(), new ReviewSummary(0, 0, PrStatus.PASSED)))
                .doesNotThrowAnyException();
    }

    @Test
    void postsRequestChangesReviewWithMarkdownSummary() throws Exception {
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<HttpMethod> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        ClientHttpConnector connector = new CapturingConnector(capturedUri, capturedMethod, capturedBody, HttpStatus.OK);
        WebClient client = new WebClientConfig().githubWebClient(
                WebClient.builder().clientConnector(connector),
                "https://api.github.com",
                "ghp_test_token"
        );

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

        new GitHubReviewPosterService(client, "ghp_test_token").postReview(samplePullRequest(), summary);

        assertThat(capturedMethod.get()).isEqualTo(HttpMethod.POST);
        assertThat(capturedUri.get().toString()).isEqualTo("https://api.github.com/repos/octocat/codeguard/pulls/42/reviews");

        JsonNode json = objectMapper.readTree(capturedBody.get());
        assertThat(json.get("commit_id").asText()).isEqualTo("sha-abc-123");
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
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<HttpMethod> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        ClientHttpConnector connector = new CapturingConnector(capturedUri, capturedMethod, capturedBody, HttpStatus.OK);
        WebClient client = new WebClientConfig().githubWebClient(
                WebClient.builder().clientConnector(connector),
                "https://api.github.com",
                "ghp_test_token"
        );

        ReviewSummary summary = new ReviewSummary(0, 0, PrStatus.PASSED, List.of());

        new GitHubReviewPosterService(client, "ghp_test_token").postReview(samplePullRequest(), summary);

        JsonNode json = objectMapper.readTree(capturedBody.get());
        assertThat(json.get("event").asText()).isEqualTo("COMMENT");
        assertThat(json.get("body").asText()).contains("PASSED").contains("0/100");
    }

    @Test
    void swallowsGitHubApiErrorsWithoutThrowing() {
        AtomicReference<URI> capturedUri = new AtomicReference<>();
        AtomicReference<HttpMethod> capturedMethod = new AtomicReference<>();
        AtomicReference<String> capturedBody = new AtomicReference<>();

        ClientHttpConnector connector = new CapturingConnector(
                capturedUri, capturedMethod, capturedBody, HttpStatus.UNPROCESSABLE_ENTITY
        );
        WebClient client = new WebClientConfig().githubWebClient(
                WebClient.builder().clientConnector(connector),
                "https://api.github.com",
                "ghp_test_token"
        );

        GitHubReviewPosterService poster = new GitHubReviewPosterService(client, "ghp_test_token");

        assertThatCode(() -> poster.postReview(samplePullRequest(), new ReviewSummary(0, 0, PrStatus.PASSED)))
                .doesNotThrowAnyException();
    }

    private PullRequest samplePullRequest() {
        Repository repo = Repository.builder()
                .githubRepoId(101L)
                .fullName("octocat/codeguard")
                .build();
        return PullRequest.builder()
                .repository(repo)
                .prNumber(42)
                .title("Test PR")
                .author("octocat")
                .headSha("sha-abc-123")
                .status(PrStatus.PENDING)
                .build();
    }

    private static final class CapturingConnector implements ClientHttpConnector {
        private final AtomicReference<URI> capturedUri;
        private final AtomicReference<HttpMethod> capturedMethod;
        private final AtomicReference<String> capturedBody;
        private final HttpStatus status;

        private CapturingConnector(
                AtomicReference<URI> capturedUri,
                AtomicReference<HttpMethod> capturedMethod,
                AtomicReference<String> capturedBody,
                HttpStatus status
        ) {
            this.capturedUri = capturedUri;
            this.capturedMethod = capturedMethod;
            this.capturedBody = capturedBody;
            this.status = status;
        }

        @Override
        public Mono<ClientHttpResponse> connect(
                HttpMethod method,
                URI uri,
                Function<? super ClientHttpRequest, Mono<Void>> requestCallback
        ) {
            capturedMethod.set(method);
            capturedUri.set(uri);
            MockClientHttpRequest mockRequest = new MockClientHttpRequest(method, uri);
            ClientHttpRequestDecorator decorator = new ClientHttpRequestDecorator(mockRequest) {
                @Override
                public Mono<Void> writeWith(org.reactivestreams.Publisher<? extends DataBuffer> body) {
                    return DataBufferUtils.join(body)
                            .doOnNext(buf -> {
                                byte[] bytes = new byte[buf.readableByteCount()];
                                buf.read(bytes);
                                DataBufferUtils.release(buf);
                                capturedBody.set(new String(bytes, StandardCharsets.UTF_8));
                            })
                            .then();
                }
            };
            return requestCallback.apply(decorator)
                    .then(Mono.fromSupplier(() -> {
                        MockClientHttpResponse response = new MockClientHttpResponse(status);
                        response.getHeaders().add(HttpHeaders.CONTENT_TYPE, "application/json");
                        DataBuffer buf = new DefaultDataBufferFactory().wrap("{}".getBytes(StandardCharsets.UTF_8));
                        response.setBody(Mono.just(buf));
                        return response;
                    }));
        }
    }
}
