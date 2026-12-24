package com.codeguard.service;

import com.codeguard.dto.GitHubRepoDto;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.entity.Repository;
import com.codeguard.entity.User;
import com.codeguard.exception.GitHubIntegrationException;
import com.codeguard.exception.GitHubNotConnectedException;
import com.codeguard.repository.RepositoryRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;

import java.security.SecureRandom;
import java.time.Duration;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lists a user's GitHub repositories and automatically installs pull_request webhooks on connect.
 */
@Slf4j
@Service
public class GitHubRepoSyncService {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final String GITHUB_API_ACCEPT = "application/vnd.github+json";
    private static final SecureRandom SECURE_RANDOM = new SecureRandom();

    private final WebClient githubOAuthWebClient;
    private final GitHubOAuthService gitHubOAuthService;
    private final RepositoryRepository repositoryRepository;
    private final String apiBaseUrl;
    private final String webhookUrl;
    private final String defaultWebhookSecret;

    public GitHubRepoSyncService(
            @Qualifier("githubOAuthWebClient") WebClient githubOAuthWebClient,
            GitHubOAuthService gitHubOAuthService,
            RepositoryRepository repositoryRepository,
            @Value("${github.api-base-url:https://api.github.com}") String apiBaseUrl,
            @Value("${github.webhook-url:https://codeguard-ai-tahv.onrender.com/api/webhooks/github}") String webhookUrl,
            @Value("${github.default-webhook-secret:}") String defaultWebhookSecret
    ) {
        this.githubOAuthWebClient = githubOAuthWebClient;
        this.gitHubOAuthService = gitHubOAuthService;
        this.repositoryRepository = repositoryRepository;
        this.apiBaseUrl = apiBaseUrl.trim().replaceAll("/+$", "");
        this.webhookUrl = webhookUrl.trim();
        this.defaultWebhookSecret = defaultWebhookSecret;
    }

    /**
     * Fetches repositories accessible to the connected GitHub user.
     */
    public List<GitHubRepoDto> listUserRepositories() {
        User user = gitHubOAuthService.getConnectedUser();

        try {
            List<GitHubRepoDto> repos = githubOAuthWebClient.get()
                    .uri(apiBaseUrl + "/user/repos?sort=updated&per_page=100")
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + user.getGithubAccessToken())
                    .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<GitHubRepoDto>>() {
                    })
                    .block(REQUEST_TIMEOUT);

            return repos != null ? repos : List.of();
        } catch (WebClientResponseException.Unauthorized ex) {
            throw new GitHubNotConnectedException(
                    "GitHub access token expired or was revoked. Please reconnect with GitHub."
            );
        } catch (WebClientResponseException ex) {
            log.error("Failed to list GitHub repos: status={} body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new GitHubIntegrationException(
                    "Failed to fetch repositories from GitHub (HTTP " + ex.getStatusCode().value() + ").",
                    HttpStatus.BAD_GATEWAY
            );
        }
    }

    /**
     * Saves the repository in the database and installs/syncs a GitHub pull_request webhook.
     */
    public RepositoryResponse connectRepository(String fullName) {
        String[] parts = parseFullName(fullName);
        String owner = parts[0];
        String repoName = parts[1];

        User user = gitHubOAuthService.getConnectedUser();
        String accessToken = user.getGithubAccessToken();

        GitHubRepoDto repoInfo = fetchRepositoryDetails(owner, repoName, accessToken);
        Optional<Repository> existingOpt = repositoryRepository.findByGithubRepoId(repoInfo.id());

        String webhookSecret = resolveWebhookSecret(existingOpt.orElse(null));
        createOrUpdateWebhook(owner, repoName, accessToken, webhookSecret);

        Repository repository = existingOpt.orElseGet(() -> Repository.builder()
                .githubRepoId(repoInfo.id())
                .build());
        repository.setUser(user);
        repository.setFullName(repoInfo.fullName());
        repository.setWebhookSecret(webhookSecret);
        repository.setIsActive(true);

        Repository saved = repositoryRepository.save(repository);
        log.info("Connected repository {} (githubRepoId={}) with automated webhook {}",
                saved.getFullName(), saved.getGithubRepoId(), webhookUrl);
        return RepositoryResponse.from(saved);
    }

    private GitHubRepoDto fetchRepositoryDetails(String owner, String repoName, String accessToken) {
        try {
            GitHubRepoDto details = githubOAuthWebClient.get()
                    .uri(apiBaseUrl + "/repos/{owner}/{repo}", owner, repoName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                    .retrieve()
                    .bodyToMono(GitHubRepoDto.class)
                    .block(REQUEST_TIMEOUT);

            if (details == null || details.id() == null || !StringUtils.hasText(details.fullName())) {
                throw new GitHubIntegrationException(
                        "GitHub returned incomplete repository details for " + owner + "/" + repoName,
                        HttpStatus.BAD_GATEWAY
                );
            }
            return details;
        } catch (WebClientResponseException.Unauthorized ex) {
            throw new GitHubNotConnectedException(
                    "GitHub access token expired or was revoked. Please reconnect with GitHub."
            );
        } catch (WebClientResponseException.NotFound ex) {
            throw new GitHubIntegrationException(
                    "Repository '" + owner + "/" + repoName + "' was not found or is inaccessible on GitHub.",
                    HttpStatus.NOT_FOUND
            );
        } catch (WebClientResponseException ex) {
            log.error("Failed to fetch repository {}/{}: status={} body={}",
                    owner, repoName, ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new GitHubIntegrationException(
                    "Failed to fetch repository metadata from GitHub.",
                    HttpStatus.BAD_GATEWAY
            );
        }
    }

    private void createOrUpdateWebhook(String owner, String repoName, String accessToken, String webhookSecret) {
        Map<String, Object> hookPayload = Map.of(
                "name", "web",
                "active", true,
                "events", List.of("pull_request"),
                "config", Map.of(
                        "url", webhookUrl,
                        "content_type", "json",
                        "secret", webhookSecret,
                        "insecure_ssl", "0"
                )
        );

        try {
            githubOAuthWebClient.post()
                    .uri(apiBaseUrl + "/repos/{owner}/{repo}/hooks", owner, repoName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(hookPayload)
                    .retrieve()
                    .toBodilessEntity()
                    .block(REQUEST_TIMEOUT);
        } catch (WebClientResponseException.Unauthorized ex) {
            throw new GitHubNotConnectedException(
                    "GitHub access token expired or was revoked. Please reconnect with GitHub."
            );
        } catch (WebClientResponseException.UnprocessableEntity ex) {
            if (!trySyncExistingWebhook(owner, repoName, accessToken, hookPayload)) {
                log.warn("GitHub rejected webhook creation for {}/{}: {}",
                        owner, repoName, ex.getResponseBodyAsString());
                throw new GitHubIntegrationException(
                        "GitHub rejected webhook registration for " + owner + "/" + repoName + ".",
                        HttpStatus.BAD_GATEWAY
                );
            }
        } catch (WebClientResponseException.Forbidden | WebClientResponseException.NotFound ex) {
            throw new GitHubIntegrationException(
                    "Admin permission is required to install a webhook on " + owner + "/" + repoName + ".",
                    HttpStatus.FORBIDDEN
            );
        } catch (WebClientResponseException ex) {
            log.error("GitHub webhook creation error for {}/{}: status={} body={}",
                    owner, repoName, ex.getStatusCode(), ex.getResponseBodyAsString());
            throw new GitHubIntegrationException(
                    "Failed to create GitHub webhook (HTTP " + ex.getStatusCode().value() + ").",
                    HttpStatus.BAD_GATEWAY
            );
        }
    }

    private boolean trySyncExistingWebhook(
            String owner,
            String repoName,
            String accessToken,
            Map<String, Object> hookPayload
    ) {
        try {
            List<GitHubHookDto> hooks = githubOAuthWebClient.get()
                    .uri(apiBaseUrl + "/repos/{owner}/{repo}/hooks", owner, repoName)
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                    .retrieve()
                    .bodyToMono(new ParameterizedTypeReference<List<GitHubHookDto>>() {
                    })
                    .block(REQUEST_TIMEOUT);

            if (hooks == null) {
                return false;
            }

            Optional<GitHubHookDto> matching = hooks.stream()
                    .filter(h -> h.config() != null && webhookUrl.equals(h.config().url()))
                    .findFirst();

            if (matching.isEmpty() || matching.get().id() == null) {
                return false;
            }

            githubOAuthWebClient.patch()
                    .uri(apiBaseUrl + "/repos/{owner}/{repo}/hooks/{hookId}", owner, repoName, matching.get().id())
                    .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                    .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                    .contentType(MediaType.APPLICATION_JSON)
                    .bodyValue(hookPayload)
                    .retrieve()
                    .toBodilessEntity()
                    .block(REQUEST_TIMEOUT);

            log.info("Synced existing GitHub webhook (hookId={}) on {}/{}",
                    matching.get().id(), owner, repoName);
            return true;
        } catch (WebClientResponseException ex) {
            log.warn("Failed to sync existing webhook on {}/{}: status={}",
                    owner, repoName, ex.getStatusCode());
            return false;
        }
    }

    private String resolveWebhookSecret(Repository existing) {
        if (existing != null && StringUtils.hasText(existing.getWebhookSecret())) {
            return existing.getWebhookSecret();
        }
        if (StringUtils.hasText(defaultWebhookSecret)) {
            return defaultWebhookSecret.trim();
        }
        byte[] bytes = new byte[32];
        SECURE_RANDOM.nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }

    private String[] parseFullName(String fullName) {
        if (!StringUtils.hasText(fullName) || !fullName.contains("/")) {
            throw new IllegalArgumentException("fullName must follow the 'owner/repo' format.");
        }
        String[] parts = fullName.trim().split("/", 2);
        if (!StringUtils.hasText(parts[0]) || !StringUtils.hasText(parts[1]) || parts[1].contains("/")) {
            throw new IllegalArgumentException("fullName must follow the 'owner/repo' format.");
        }
        return parts;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GitHubHookDto(Long id, HookConfig config) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record HookConfig(String url) {
    }
}
