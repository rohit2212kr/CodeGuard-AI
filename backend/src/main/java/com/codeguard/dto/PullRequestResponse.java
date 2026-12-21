package com.codeguard.dto;

import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;

import java.time.Instant;
import java.util.UUID;

/**
 * Pull request summary projection returned by {@code GET /api/pull-requests}.
 */
public record PullRequestResponse(
        UUID id,
        UUID repoId,
        String repoFullName,
        Integer prNumber,
        String title,
        String author,
        PrStatus status,
        Integer overallRiskScore,
        long findingsCount,
        Instant updatedAt
) {

    public static PullRequestResponse from(PullRequest pr, long findingsCount) {
        return new PullRequestResponse(
                pr.getId(),
                pr.getRepository().getId(),
                pr.getRepository().getFullName(),
                pr.getPrNumber(),
                pr.getTitle(),
                pr.getAuthor(),
                pr.getStatus(),
                pr.getOverallRiskScore(),
                findingsCount,
                pr.getUpdatedAt()
        );
    }
}
