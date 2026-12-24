package com.codeguard.service;

import com.codeguard.dto.GitHubWebhookPayload;
import com.codeguard.dto.WebhookResponse;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.Repository;
import com.codeguard.exception.InvalidSignatureException;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.security.WebhookSignatureVerifier;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Processes incoming GitHub webhooks, verifies HMAC signatures, persists PR metadata,
 * fetches PR diffs, and triggers the hybrid code review pipeline.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class WebhookService {

    private static final String PULL_REQUEST_EVENT = "pull_request";
    private static final Set<String> SUPPORTED_ACTIONS = Set.of("opened", "synchronize");

    private final ObjectMapper objectMapper;
    private final RepositoryRepository repositoryRepository;
    private final PullRequestRepository pullRequestRepository;
    private final WebhookSignatureVerifier signatureVerifier;
    private final GitHubApiService gitHubApiService;
    private final CodeReviewService codeReviewService;
    private final GitHubReviewPosterService gitHubReviewPosterService;

    /**
     * Handles a raw GitHub webhook delivery and returns a summary response.
     */
    public WebhookResponse handleGitHubWebhook(String rawPayload, String eventType, String signature) {
        if (!PULL_REQUEST_EVENT.equalsIgnoreCase(eventType)) {
            log.info("Ignoring unsupported GitHub webhook event: {}", eventType);
            return WebhookResponse.ignored("Ignored event: " + eventType);
        }

        GitHubWebhookPayload payload = parsePayload(rawPayload);
        if (!SUPPORTED_ACTIONS.contains(payload.action())) {
            log.info("Ignoring pull_request action '{}' for repository {}",
                    payload.action(),
                    payload.repository() != null ? payload.repository().fullName() : "unknown");
            return WebhookResponse.ignored("Ignored pull_request action: " + payload.action());
        }

        validateRequiredFields(payload);

        Optional<Repository> repoOpt = repositoryRepository.findByGithubRepoId(payload.repository().id());
        if (repoOpt.isEmpty() || !Boolean.TRUE.equals(repoOpt.get().getIsActive())) {
            log.info("Ignoring webhook for unknown or inactive repository githubRepoId={} ({})",
                    payload.repository().id(), payload.repository().fullName());
            return WebhookResponse.ignored("Repository not registered or inactive");
        }

        Repository repository = repoOpt.get();
        UUID repoId = repository.getId();
        String repoFullName = repository.getFullName();
        String oauthToken = repository.getUser() != null ? repository.getUser().getGithubAccessToken() : null;

        if (!signatureVerifier.verify(rawPayload, repository.getWebhookSecret(), signature)) {
            log.warn("Rejected webhook with invalid signature for {} PR #{}",
                    repoFullName, payload.number());
            throw new InvalidSignatureException("Invalid or missing GitHub webhook signature");
        }

        PullRequest pullRequest = upsertPullRequest(repository, payload);
        int prNumber = pullRequest.getPrNumber();
        String headSha = pullRequest.getHeadSha();

        String diff = StringUtils.hasText(oauthToken)
                ? gitHubApiService.fetchPullRequestDiff(repoFullName, prNumber, oauthToken)
                : gitHubApiService.fetchPullRequestDiff(repoFullName, prNumber);
        log.debug("Fetched diff for {} PR #{} ({} chars)", repoFullName, prNumber, diff.length());

        ReviewSummary summary = codeReviewService.reviewPullRequest(pullRequest, repoId, repoFullName, diff);
        gitHubReviewPosterService.postReview(repoFullName, prNumber, headSha, oauthToken, summary);

        return WebhookResponse.processed(
                prNumber,
                diff.length(),
                summary.riskScore(),
                summary.findingsCount(),
                summary.prStatus()
        );
    }

    private GitHubWebhookPayload parsePayload(String rawPayload) {
        if (!StringUtils.hasText(rawPayload)) {
            throw new IllegalArgumentException("Webhook payload must not be empty");
        }
        try {
            return objectMapper.readValue(rawPayload, GitHubWebhookPayload.class);
        } catch (JsonProcessingException ex) {
            throw new IllegalArgumentException("Invalid GitHub webhook JSON payload", ex);
        }
    }

    private void validateRequiredFields(GitHubWebhookPayload payload) {
        if (payload.number() == null
                || payload.repository() == null
                || payload.repository().id() == null
                || payload.pullRequest() == null
                || !StringUtils.hasText(payload.pullRequest().title())
                || payload.pullRequest().user() == null
                || !StringUtils.hasText(payload.pullRequest().user().login())
                || payload.pullRequest().head() == null
                || !StringUtils.hasText(payload.pullRequest().head().sha())) {
            throw new IllegalArgumentException("Missing required pull_request fields in webhook payload");
        }
    }

    private PullRequest upsertPullRequest(Repository repository, GitHubWebhookPayload payload) {
        PullRequest pullRequest = pullRequestRepository
                .findByRepositoryIdAndPrNumber(repository.getId(), payload.number())
                .orElseGet(() -> PullRequest.builder()
                        .repository(repository)
                        .prNumber(payload.number())
                        .build());

        pullRequest.setRepository(repository);
        pullRequest.setTitle(payload.pullRequest().title());
        pullRequest.setAuthor(payload.pullRequest().user().login());
        pullRequest.setHeadSha(payload.pullRequest().head().sha());
        pullRequest.setStatus(PrStatus.PENDING);
        pullRequest.setOverallRiskScore(0);

        return pullRequestRepository.save(pullRequest);
    }
}
