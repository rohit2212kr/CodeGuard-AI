package com.codeguard.service;

import com.codeguard.dto.WebhookResponse;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.Repository;
import com.codeguard.exception.InvalidSignatureException;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.security.WebhookSignatureVerifier;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class WebhookServiceTest {

    private static final String SECRET = "repo-webhook-secret";
    private static final long GITHUB_REPO_ID = 987654L;

    @Mock
    private RepositoryRepository repositoryRepository;

    @Mock
    private PullRequestRepository pullRequestRepository;

    @Mock
    private GitHubApiService gitHubApiService;

    @Mock
    private CodeReviewService codeReviewService;

    @Mock
    private GitHubReviewPosterService gitHubReviewPosterService;

    private WebhookService webhookService;

    @BeforeEach
    void setUp() {
        webhookService = new WebhookService(
                new ObjectMapper(),
                repositoryRepository,
                pullRequestRepository,
                new WebhookSignatureVerifier(),
                gitHubApiService,
                codeReviewService,
                gitHubReviewPosterService
        );
    }

    @Test
    void ignoresNonPullRequestEventCleanly() {
        WebhookResponse response = webhookService.handleGitHubWebhook("{\"zen\":\"Keep it simple\"}", "ping", null);

        assertThat(response.status()).isEqualTo("IGNORED");
        verifyNoInteractions(repositoryRepository, pullRequestRepository, gitHubApiService, codeReviewService);
    }

    @Test
    void ignoresUnsupportedPullRequestActionCleanly() {
        String payload = samplePayload("closed");

        WebhookResponse response = webhookService.handleGitHubWebhook(payload, "pull_request", null);

        assertThat(response.status()).isEqualTo("IGNORED");
        verifyNoInteractions(repositoryRepository, pullRequestRepository, gitHubApiService, codeReviewService);
    }

    @Test
    void ignoresUnknownOrInactiveRepositoryCleanly() {
        String payload = samplePayload("opened");
        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.empty());

        WebhookResponse unknownResp = webhookService.handleGitHubWebhook(payload, "pull_request", "sha256=abc");
        assertThat(unknownResp.status()).isEqualTo("IGNORED");

        Repository inactiveRepo = activeRepo();
        inactiveRepo.setIsActive(false);
        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.of(inactiveRepo));

        WebhookResponse inactiveResp = webhookService.handleGitHubWebhook(payload, "pull_request", "sha256=abc");
        assertThat(inactiveResp.status()).isEqualTo("IGNORED");

        verifyNoInteractions(pullRequestRepository, gitHubApiService, codeReviewService);
    }

    @Test
    void rejectsInvalidSignatureWithInvalidSignatureException() {
        String payload = samplePayload("opened");
        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.of(activeRepo()));

        assertThatThrownBy(() -> webhookService.handleGitHubWebhook(payload, "pull_request", "sha256=deadbeef"))
                .isInstanceOf(InvalidSignatureException.class);

        verify(pullRequestRepository, never()).save(any());
        verifyNoInteractions(gitHubApiService, codeReviewService);
    }

    @Test
    void processesOpenedPullRequestFetchesDiffAndTriggersReviewPipeline() throws Exception {
        String payload = samplePayload("opened");
        Repository repo = activeRepo();
        String validSignature = computeSignature(payload, SECRET);
        String diff = "diff --git a/App.java b/App.java\n+System.out.println(\"hi\");\n";

        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.of(repo));
        when(pullRequestRepository.findByRepositoryIdAndPrNumber(repo.getId(), 17)).thenReturn(Optional.empty());
        when(pullRequestRepository.save(any(PullRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(gitHubApiService.fetchPullRequestDiff("octocat/codeguard", 17)).thenReturn(diff);
        when(codeReviewService.reviewPullRequest(any(PullRequest.class), any(UUID.class), any(String.class), any(String.class)))
                .thenReturn(new ReviewSummary(1, 25, PrStatus.CHANGES_REQUESTED));

        WebhookResponse response = webhookService.handleGitHubWebhook(payload, "pull_request", validSignature);

        assertThat(response.status()).isEqualTo("PROCESSED");
        assertThat(response.prNumber()).isEqualTo(17);
        assertThat(response.diffLength()).isEqualTo(diff.length());
        assertThat(response.riskScore()).isEqualTo(25);
        assertThat(response.findingsCount()).isEqualTo(1);
        assertThat(response.prStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);

        ArgumentCaptor<PullRequest> captor = ArgumentCaptor.forClass(PullRequest.class);
        verify(pullRequestRepository).save(captor.capture());
        PullRequest saved = captor.getValue();
        assertThat(saved.getRepository()).isEqualTo(repo);
        assertThat(saved.getPrNumber()).isEqualTo(17);
        assertThat(saved.getTitle()).isEqualTo("Add signature check");
        assertThat(saved.getAuthor()).isEqualTo("octocat");
        assertThat(saved.getHeadSha()).isEqualTo("abc123456789");
        assertThat(saved.getStatus()).isEqualTo(PrStatus.PENDING);

        verify(codeReviewService).reviewPullRequest(saved, repo.getId(), "octocat/codeguard", diff);
        verify(gitHubReviewPosterService).postReview(
                "octocat/codeguard",
                17,
                "abc123456789",
                null,
                new ReviewSummary(1, 25, PrStatus.CHANGES_REQUESTED)
        );
    }

    private Repository activeRepo() {
        return Repository.builder()
                .id(UUID.randomUUID())
                .githubRepoId(GITHUB_REPO_ID)
                .fullName("octocat/codeguard")
                .webhookSecret(SECRET)
                .isActive(true)
                .build();
    }

    private String samplePayload(String action) {
        return """
                {
                  "action": "%s",
                  "number": 17,
                  "repository": {
                    "id": %d,
                    "full_name": "octocat/codeguard"
                  },
                  "pull_request": {
                    "title": "Add signature check",
                    "user": {
                      "login": "octocat"
                    },
                    "head": {
                      "sha": "abc123456789"
                    }
                  }
                }
                """.formatted(action, GITHUB_REPO_ID);
    }

    private String computeSignature(String payload, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(payload.getBytes(StandardCharsets.UTF_8));
        return "sha256=" + HexFormat.of().formatHex(digest);
    }
}
