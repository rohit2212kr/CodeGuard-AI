package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * Posts automated code review summaries back to GitHub pull requests via the GitHub REST API.
 */
@Slf4j
@Service
public class GitHubReviewPosterService {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final int MAX_TOP_FINDINGS = 10;

    private final WebClient githubWebClient;
    private final String githubToken;

    public GitHubReviewPosterService(
            @Qualifier("githubWebClient") WebClient githubWebClient,
            @Value("${github.token:}") String githubToken
    ) {
        this.githubWebClient = githubWebClient;
        this.githubToken = githubToken;
    }

    /**
     * Posts a PR review summary to GitHub using plain resolved PR metadata (avoiding lazy JPA proxies).
     * Skips gracefully if no token is available and swallows HTTP/network errors so persisted MySQL findings are never rolled back.
     */
    public void postReview(
            String fullName,
            int prNumber,
            String commitId,
            String oauthToken,
            ReviewSummary summary
    ) {
        if (summary == null) {
            return;
        }
        String effectiveToken = StringUtils.hasText(githubToken) ? githubToken.trim() : oauthToken;

        if (!StringUtils.hasText(effectiveToken)) {
            log.warn("GitHub token is not configured (github.token is blank); skipping PR review comment for {} PR #{}.",
                    fullName, prNumber);
            return;
        }

        if (!StringUtils.hasText(fullName) || !fullName.contains("/")) {
            log.warn("Cannot post GitHub PR review: invalid repository full_name '{}'", fullName);
            return;
        }

        String[] parts = fullName.split("/", 2);
        String owner = parts[0];
        String repo = parts[1];
        if (!StringUtils.hasText(owner) || !StringUtils.hasText(repo)) {
            log.warn("Cannot post GitHub PR review: invalid repository full_name '{}'", fullName);
            return;
        }

        String event = resolveReviewEvent(summary.prStatus());
        String body = buildMarkdownBody(summary);
        String token = effectiveToken.trim();

        try {
            submitReview(owner, repo, prNumber, commitId, event, body, token);
            log.info("Posted GitHub PR review (event={}) to {} PR #{}",
                    event, fullName, prNumber);
        } catch (WebClientResponseException.UnprocessableEntity ex) {
            if ("REQUEST_CHANGES".equals(event)) {
                log.warn("GitHub returned HTTP 422 for REQUEST_CHANGES on {} PR #{} ({}); retrying with COMMENT.",
                        fullName, prNumber, ex.getResponseBodyAsString());
                retryAsComment(owner, repo, fullName, prNumber, commitId, body, token);
            } else {
                log.warn("Failed to post GitHub review to {} PR #{}: HTTP {} - {}",
                        fullName, prNumber, ex.getStatusCode(), ex.getResponseBodyAsString());
            }
        } catch (WebClientResponseException ex) {
            log.warn("Failed to post GitHub review to {} PR #{}: HTTP {} - {}",
                    fullName, prNumber, ex.getStatusCode(), ex.getResponseBodyAsString());
        } catch (Exception ex) {
            log.warn("Failed to post GitHub review to {} PR #{}: {}",
                    fullName, prNumber, ex.getMessage());
        }
    }

    private void retryAsComment(
            String owner,
            String repo,
            String fullName,
            int prNumber,
            String commitId,
            String body,
            String token
    ) {
        try {
            submitReview(owner, repo, prNumber, commitId, "COMMENT", body, token);
            log.info("Posted GitHub PR review fallback (event=COMMENT) to {} PR #{}",
                    fullName, prNumber);
        } catch (WebClientResponseException ex) {
            log.warn("Fallback COMMENT review failed on {} PR #{}: HTTP {} - {}",
                    fullName, prNumber, ex.getStatusCode(), ex.getResponseBodyAsString());
        } catch (Exception ex) {
            log.warn("Fallback COMMENT review failed on {} PR #{}: {}",
                    fullName, prNumber, ex.getMessage());
        }
    }

    private void submitReview(
            String owner,
            String repo,
            int prNumber,
            String commitId,
            String event,
            String body,
            String token
    ) {
        Map<String, Object> payload = Map.of(
                "commit_id", commitId,
                "event", event,
                "body", body
        );

        githubWebClient.post()
                .uri("/repos/{owner}/{repo}/pulls/{prNumber}/reviews", owner, repo, prNumber)
                .contentType(MediaType.APPLICATION_JSON)
                .headers(headers -> headers.setBearerAuth(token))
                .bodyValue(payload)
                .retrieve()
                .toBodilessEntity()
                .block(REQUEST_TIMEOUT);
    }

    String resolveReviewEvent(PrStatus prStatus) {
        return prStatus == PrStatus.CHANGES_REQUESTED ? "REQUEST_CHANGES" : "COMMENT";
    }

    String buildMarkdownBody(ReviewSummary summary) {
        List<ReviewFindingDto> findings = summary.findings() != null ? summary.findings() : List.of();
        Map<RuleSeverity, Long> counts = countBySeverity(findings);

        StringBuilder sb = new StringBuilder();
        sb.append("## CodeGuard AI Review Summary\n\n");
        sb.append("- **Status:** `").append(summary.prStatus()).append("`\n");
        sb.append("- **Risk Score:** `").append(summary.riskScore()).append("/100`\n");
        sb.append("- **Total Findings:** `").append(summary.findingsCount()).append("`\n");
        sb.append("- **Severity Breakdown:** ")
                .append("CRITICAL: ").append(counts.get(RuleSeverity.CRITICAL))
                .append(" | HIGH: ").append(counts.get(RuleSeverity.HIGH))
                .append(" | MEDIUM: ").append(counts.get(RuleSeverity.MEDIUM))
                .append(" | LOW: ").append(counts.get(RuleSeverity.LOW))
                .append("\n");

        if (findings.isEmpty()) {
            sb.append("\nNo security, bug, or team-rule issues were detected in this diff.");
            return sb.toString();
        }

        sb.append("\n### Top Findings\n\n");
        int limit = Math.min(findings.size(), MAX_TOP_FINDINGS);
        for (int i = 0; i < limit; i++) {
            ReviewFindingDto finding = findings.get(i);
            String location = finding.lineNumber() != null
                    ? finding.filePath() + ":" + finding.lineNumber()
                    : finding.filePath();

            sb.append(i + 1).append(". **[")
                    .append(finding.severity()).append(" / ")
                    .append(finding.category()).append("]** `")
                    .append(location).append("` (").append(finding.source()).append(")\n");
            sb.append("   - **Issue:** ").append(finding.description()).append("\n");
            if (StringUtils.hasText(finding.suggestedFix())) {
                sb.append("   - **Suggested Fix:** ").append(finding.suggestedFix()).append("\n");
            }
        }

        if (findings.size() > MAX_TOP_FINDINGS) {
            sb.append("\n_...and ").append(findings.size() - MAX_TOP_FINDINGS)
                    .append(" more finding(s). View full details in the CodeGuard AI dashboard._");
        }

        return sb.toString();
    }

    private Map<RuleSeverity, Long> countBySeverity(List<ReviewFindingDto> findings) {
        Map<RuleSeverity, Long> counts = new EnumMap<>(RuleSeverity.class);
        for (RuleSeverity severity : RuleSeverity.values()) {
            counts.put(severity, 0L);
        }
        for (ReviewFindingDto finding : findings) {
            if (finding != null && finding.severity() != null) {
                counts.computeIfPresent(finding.severity(), (k, v) -> v + 1);
            }
        }
        return counts;
    }
}
