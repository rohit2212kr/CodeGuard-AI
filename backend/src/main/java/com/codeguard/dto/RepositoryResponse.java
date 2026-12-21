package com.codeguard.dto;

import com.codeguard.entity.Repository;

import java.time.Instant;
import java.util.UUID;

/**
 * Public repository projection for the dashboard API (omits webhookSecret).
 */
public record RepositoryResponse(
        UUID id,
        Long githubRepoId,
        String fullName,
        Boolean isActive,
        Instant createdAt
) {

    public static RepositoryResponse from(Repository repo) {
        return new RepositoryResponse(
                repo.getId(),
                repo.getGithubRepoId(),
                repo.getFullName(),
                repo.getIsActive(),
                repo.getCreatedAt()
        );
    }
}
