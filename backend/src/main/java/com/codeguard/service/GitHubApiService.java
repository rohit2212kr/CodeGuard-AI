package com.codeguard.service;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.time.Duration;

/**
 * Client for fetching pull request diffs from the GitHub REST API.
 */
@Slf4j
@Service
public class GitHubApiService {

    private static final String GITHUB_DIFF_MEDIA_TYPE = "application/vnd.github.v3.diff";
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);

    private final WebClient githubWebClient;

    public GitHubApiService(@Qualifier("githubWebClient") WebClient githubWebClient) {
        this.githubWebClient = githubWebClient;
    }

    /**
     * Fetches the raw unified diff for the given repository ({@code owner/repo}) and PR number.
     */
    public String fetchPullRequestDiff(String fullName, int prNumber) {
        return fetchPullRequestDiff(fullName, prNumber, null);
    }

    /**
     * Fetches the raw unified diff using an optional OAuth bearer token override when provided.
     */
    public String fetchPullRequestDiff(String fullName, int prNumber, String oauthToken) {
        if (!StringUtils.hasText(fullName) || !fullName.contains("/")) {
            throw new IllegalArgumentException("Invalid GitHub repository full_name: " + fullName);
        }

        String[] parts = fullName.split("/", 2);
        String owner = parts[0];
        String repo = parts[1];
        if (!StringUtils.hasText(owner) || !StringUtils.hasText(repo)) {
            throw new IllegalArgumentException("Invalid GitHub repository full_name: " + fullName);
        }

        try {
            String diff = githubWebClient.get()
                    .uri("/repos/{owner}/{repo}/pulls/{prNumber}", owner, repo, prNumber)
                    .header(HttpHeaders.ACCEPT, GITHUB_DIFF_MEDIA_TYPE)
                    .headers(headers -> {
                        if (StringUtils.hasText(oauthToken)) {
                            headers.setBearerAuth(oauthToken.trim());
                        }
                    })
                    .retrieve()
                    .bodyToMono(String.class)
                    .blockOptional(REQUEST_TIMEOUT)
                    .orElse("");

            log.debug("Fetched diff for {} PR #{} ({} chars)", fullName, prNumber, diff.length());
            return diff;
        } catch (WebClientResponseException ex) {
            log.error("GitHub API error fetching diff for {} PR #{}: status={} body={}",
                    fullName, prNumber, ex.getStatusCode(), ex.getResponseBodyAsString());
            throw ex;
        }
    }
}
