package com.codeguard.controller;

import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.Repository;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.security.WebhookSignatureVerifier;
import com.codeguard.service.CodeReviewService;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import com.codeguard.service.GitHubApiService;
import com.codeguard.service.GitHubReviewPosterService;
import com.codeguard.service.WebhookService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.HexFormat;
import java.util.Optional;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(WebhookController.class)
@Import({WebhookService.class, WebhookSignatureVerifier.class})
class WebhookControllerTest {

    private static final String SECRET = "test-webhook-secret";
    private static final long GITHUB_REPO_ID = 112233L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RepositoryRepository repositoryRepository;

    @MockitoBean
    private PullRequestRepository pullRequestRepository;

    @MockitoBean
    private GitHubApiService gitHubApiService;

    @MockitoBean
    private CodeReviewService codeReviewService;

    @MockitoBean
    private GitHubReviewPosterService gitHubReviewPosterService;

    @Test
    void invalidSignatureReturns401Unauthorized() throws Exception {
        Repository repo = Repository.builder()
                .id(UUID.randomUUID())
                .githubRepoId(GITHUB_REPO_ID)
                .fullName("octocat/codeguard")
                .webhookSecret(SECRET)
                .isActive(true)
                .build();
        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.of(repo));

        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .header("X-Hub-Signature-256", "sha256=00000000000000000000000000000000")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(samplePullRequestPayload("opened")))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.error").value("Unauthorized"))
                .andExpect(jsonPath("$.message").exists());
    }

    @Test
    void pingEventIsIgnoredWith200Ok() throws Exception {
        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "ping")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"zen\":\"Responsive is better than fast.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IGNORED"));
    }

    @Test
    void closedPullRequestActionIsIgnoredWith200Ok() throws Exception {
        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(samplePullRequestPayload("closed")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("IGNORED"));
    }

    @Test
    void validSynchronizeWebhookReturns200WithReviewSummary() throws Exception {
        String payload = samplePullRequestPayload("synchronize");
        String diff = "diff --git a/a b/a\n+line\n";
        Repository repo = Repository.builder()
                .id(UUID.randomUUID())
                .githubRepoId(GITHUB_REPO_ID)
                .fullName("octocat/codeguard")
                .webhookSecret(SECRET)
                .isActive(true)
                .build();

        when(repositoryRepository.findByGithubRepoId(GITHUB_REPO_ID)).thenReturn(Optional.of(repo));
        when(pullRequestRepository.findByRepositoryIdAndPrNumber(repo.getId(), 5)).thenReturn(Optional.empty());
        when(pullRequestRepository.save(any(PullRequest.class))).thenAnswer(inv -> inv.getArgument(0));
        when(gitHubApiService.fetchPullRequestDiff("octocat/codeguard", 5)).thenReturn(diff);
        when(codeReviewService.reviewPullRequest(any(PullRequest.class), eq(repo.getId()), eq("octocat/codeguard"), eq(diff)))
                .thenReturn(new ReviewSummary(0, 0, PrStatus.PASSED));

        mockMvc.perform(post("/api/webhooks/github")
                        .header("X-GitHub-Event", "pull_request")
                        .header("X-Hub-Signature-256", computeSignature(payload, SECRET))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("PROCESSED"))
                .andExpect(jsonPath("$.prNumber").value(5))
                .andExpect(jsonPath("$.diffLength").value(diff.length()))
                .andExpect(jsonPath("$.riskScore").value(0))
                .andExpect(jsonPath("$.findingsCount").value(0))
                .andExpect(jsonPath("$.prStatus").value("PASSED"));
    }

    private String samplePullRequestPayload(String action) {
        return """
                {
                  "action": "%s",
                  "number": 5,
                  "repository": {
                    "id": %d,
                    "full_name": "octocat/codeguard"
                  },
                  "pull_request": {
                    "title": "Fix race condition",
                    "user": {
                      "login": "octocat"
                    },
                    "head": {
                      "sha": "deadbeef1234"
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
