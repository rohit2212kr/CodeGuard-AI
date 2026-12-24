package com.codeguard.dto;

import jakarta.validation.constraints.NotBlank;

/**
 * Request payload for {@code POST /api/github/repos/connect}.
 */
public record ConnectGitHubRepoRequest(
        @NotBlank(message = "fullName is required") String fullName
) {
}
