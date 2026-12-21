package com.codeguard.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Minimal subset of GitHub's pull_request webhook payload required by CodeGuard AI.
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubWebhookPayload(
        String action,
        Integer number,
        RepositoryInfo repository,
        @JsonProperty("pull_request") PullRequestInfo pullRequest
) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record RepositoryInfo(
            Long id,
            @JsonProperty("full_name") String fullName
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record PullRequestInfo(
            String title,
            UserInfo user,
            HeadInfo head
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record UserInfo(
            String login
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record HeadInfo(
            String sha
    ) {
    }
}
