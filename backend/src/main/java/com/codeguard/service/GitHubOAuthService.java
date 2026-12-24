package com.codeguard.service;

import com.codeguard.dto.GitHubAuthStatusResponse;
import com.codeguard.entity.User;
import com.codeguard.exception.GitHubIntegrationException;
import com.codeguard.exception.GitHubNotConnectedException;
import com.codeguard.repository.UserRepository;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.springframework.web.reactive.function.client.WebClient;
import org.springframework.web.reactive.function.client.WebClientResponseException;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

/**
 * Manages the GitHub OAuth 2.0 web flow, token exchange, and user token persistence.
 */
@Slf4j
@Service
public class GitHubOAuthService {

    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(30);
    private static final String OAUTH_SCOPE = "repo,admin:repo_hook";
    private static final String GITHUB_API_ACCEPT = "application/vnd.github+json";

    private final WebClient githubOAuthWebClient;
    private final UserRepository userRepository;
    private final String oauthBaseUrl;
    private final String apiBaseUrl;
    private final String clientId;
    private final String clientSecret;
    private final String redirectUri;
    private final String frontendUrl;

    public GitHubOAuthService(
            @Qualifier("githubOAuthWebClient") WebClient githubOAuthWebClient,
            UserRepository userRepository,
            @Value("${github.oauth-base-url:https://github.com}") String oauthBaseUrl,
            @Value("${github.api-base-url:https://api.github.com}") String apiBaseUrl,
            @Value("${github.oauth.client-id:}") String clientId,
            @Value("${github.oauth.client-secret:}") String clientSecret,
            @Value("${github.oauth.redirect-uri:https://codeguard-ai-tahv.onrender.com/api/auth/github/callback}") String redirectUri,
            @Value("${app.frontend-url:http://localhost:5173}") String frontendUrl
    ) {
        this.githubOAuthWebClient = githubOAuthWebClient;
        this.userRepository = userRepository;
        this.oauthBaseUrl = stripTrailingSlashes(oauthBaseUrl);
        this.apiBaseUrl = stripTrailingSlashes(apiBaseUrl);
        this.clientId = clientId;
        this.clientSecret = clientSecret;
        this.redirectUri = redirectUri;
        this.frontendUrl = stripTrailingSlashes(frontendUrl);
    }

    /**
     * Builds the GitHub OAuth authorize URL requesting {@code repo,admin:repo_hook} scope.
     */
    public URI buildAuthorizeUri() {
        if (!StringUtils.hasText(clientId)) {
            throw new GitHubIntegrationException(
                    "GITHUB_CLIENT_ID is not configured on the backend.",
                    HttpStatus.SERVICE_UNAVAILABLE
            );
        }

        return UriComponentsBuilder.fromUriString(oauthBaseUrl + "/login/oauth/authorize")
                .queryParam("client_id", clientId.trim())
                .queryParam("redirect_uri", redirectUri.trim())
                .queryParam("scope", OAUTH_SCOPE)
                .encode()
                .build()
                .toUri();
    }

    /**
     * Exchanges the OAuth authorization {@code code} for an access token, persists the GitHub user,
     * and returns the frontend redirect URI.
     */
    @Transactional
    public URI handleCallback(String code, String error) {
        if (StringUtils.hasText(error)) {
            log.warn("GitHub OAuth callback returned error: {}", error);
            return buildFrontendErrorRedirect("GitHub authorization was cancelled or denied.");
        }
        if (!StringUtils.hasText(code)) {
            return buildFrontendErrorRedirect("Missing GitHub authorization code.");
        }
        if (!StringUtils.hasText(clientId) || !StringUtils.hasText(clientSecret)) {
            log.error("GitHub OAuth callback failed: GITHUB_CLIENT_ID or GITHUB_CLIENT_SECRET is blank.");
            return buildFrontendErrorRedirect("GitHub OAuth credentials are not configured on the server.");
        }

        try {
            TokenResponse tokenResponse = exchangeCodeForToken(code.trim());
            if (tokenResponse == null || !StringUtils.hasText(tokenResponse.accessToken())) {
                String reason = tokenResponse != null && StringUtils.hasText(tokenResponse.errorDescription())
                        ? tokenResponse.errorDescription()
                        : "Failed to exchange GitHub authorization code.";
                log.warn("GitHub OAuth token exchange did not return an access_token: {}", reason);
                return buildFrontendErrorRedirect(reason);
            }

            String accessToken = tokenResponse.accessToken().trim();
            GitHubUserResponse profile = fetchGitHubUser(accessToken);
            if (profile == null || profile.id() == null || !StringUtils.hasText(profile.login())) {
                log.warn("GitHub /user returned incomplete profile during OAuth callback.");
                return buildFrontendErrorRedirect("Unable to read GitHub user profile.");
            }

            User user = userRepository.findByGithubId(profile.id())
                    .orElseGet(() -> User.builder()
                            .githubId(profile.id())
                            .username(profile.login())
                            .build());
            user.setUsername(profile.login());
            user.setEmail(profile.email());
            user.setAvatarUrl(profile.avatarUrl());
            user.setGithubAccessToken(accessToken);
            user.setTokenUpdatedAt(Instant.now());
            userRepository.save(user);

            log.info("Stored GitHub OAuth connection for user '{}' (githubId={})",
                    user.getUsername(), user.getGithubId());

            return UriComponentsBuilder.fromUriString(frontendUrl + "/")
                    .queryParam("github", "connected")
                    .encode()
                    .build()
                    .toUri();
        } catch (WebClientResponseException ex) {
            log.error("GitHub OAuth callback HTTP error: status={} body={}",
                    ex.getStatusCode(), ex.getResponseBodyAsString());
            return buildFrontendErrorRedirect("GitHub API rejected the OAuth exchange.");
        } catch (Exception ex) {
            log.error("Unexpected error during GitHub OAuth callback: {}", ex.getMessage());
            return buildFrontendErrorRedirect("GitHub OAuth connection failed.");
        }
    }

    @Transactional(readOnly = true)
    public GitHubAuthStatusResponse getAuthStatus() {
        return userRepository.findFirstByGithubAccessTokenIsNotNullOrderByTokenUpdatedAtDesc()
                .map(user -> new GitHubAuthStatusResponse(true, user.getUsername()))
                .orElseGet(() -> new GitHubAuthStatusResponse(false, null));
    }

    @Transactional(readOnly = true)
    public User getConnectedUser() {
        return userRepository.findFirstByGithubAccessTokenIsNotNullOrderByTokenUpdatedAtDesc()
                .orElseThrow(() -> new GitHubNotConnectedException(
                        "GitHub account is not connected. Authorize via Connect with GitHub first."
                ));
    }

    private TokenResponse exchangeCodeForToken(String code) {
        Map<String, String> payload = Map.of(
                "client_id", clientId.trim(),
                "client_secret", clientSecret.trim(),
                "code", code,
                "redirect_uri", redirectUri.trim()
        );

        return githubOAuthWebClient.post()
                .uri(oauthBaseUrl + "/login/oauth/access_token")
                .bodyValue(payload)
                .retrieve()
                .bodyToMono(TokenResponse.class)
                .block(REQUEST_TIMEOUT);
    }

    private GitHubUserResponse fetchGitHubUser(String accessToken) {
        return githubOAuthWebClient.get()
                .uri(apiBaseUrl + "/user")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                .header(HttpHeaders.ACCEPT, GITHUB_API_ACCEPT)
                .retrieve()
                .bodyToMono(GitHubUserResponse.class)
                .block(REQUEST_TIMEOUT);
    }

    private URI buildFrontendErrorRedirect(String message) {
        return UriComponentsBuilder.fromUriString(frontendUrl + "/")
                .queryParam("github", "error")
                .queryParam("message", message)
                .encode()
                .build()
                .toUri();
    }

    private String stripTrailingSlashes(String value) {
        return value == null ? "" : value.trim().replaceAll("/+$", "");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record TokenResponse(
            @JsonProperty("access_token") String accessToken,
            String error,
            @JsonProperty("error_description") String errorDescription
    ) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    private record GitHubUserResponse(
            Long id,
            String login,
            String email,
            @JsonProperty("avatar_url") String avatarUrl
    ) {
    }
}
