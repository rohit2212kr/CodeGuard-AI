package com.codeguard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

import java.util.UUID;

/**
 * Request payload to register a GitHub repository in CodeGuard AI.
 */
public record CreateRepositoryRequest(
        @NotNull(message = "githubRepoId is required") Long githubRepoId,
        @NotBlank(message = "fullName is required") String fullName,
        String webhookSecret,
        Boolean isActive,
        UUID userId
) {
}
