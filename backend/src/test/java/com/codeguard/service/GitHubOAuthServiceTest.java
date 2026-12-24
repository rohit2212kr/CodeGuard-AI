package com.codeguard.service;

import com.codeguard.dto.GitHubAuthStatusResponse;
import com.codeguard.entity.User;
import com.codeguard.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GitHubOAuthServiceTest {

    @Mock
    private UserRepository userRepository;

    @Test
    void buildAuthorizeUriContainsScopeAndCallback() {
        GitHubOAuthService service = createService(req -> Mono.empty());

        URI uri = service.buildAuthorizeUri();

        assertThat(uri.toString())
                .startsWith("https://github.com/login/oauth/authorize")
                .contains("client_id=client-123")
                .contains("redirect_uri=https://codeguard-ai-tahv.onrender.com/api/auth/github/callback")
                .contains("scope=repo,admin:repo_hook");
    }

    @Test
    void handleCallbackExchangesCodePersistsTokenAndRedirectsToFrontend() {
        ExchangeFunction exchange = request -> {
            if (request.method() == HttpMethod.POST
                    && request.url().toString().equals("https://github.com/login/oauth/access_token")) {
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"access_token\":\"gho_test_token_123\"}")
                        .build());
            }
            if (request.method() == HttpMethod.GET
                    && request.url().toString().equals("https://api.github.com/user")) {
                assertThat(request.headers().getFirst(HttpHeaders.AUTHORIZATION))
                        .isEqualTo("Bearer gho_test_token_123");
                return Mono.just(ClientResponse.create(HttpStatus.OK)
                        .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                        .body("{\"id\":777,\"login\":\"octocat\",\"email\":\"octo@github.com\",\"avatar_url\":\"https://avatars/777\"}")
                        .build());
            }
            return Mono.error(new AssertionError("Unexpected request: " + request.url()));
        };

        when(userRepository.findByGithubId(777L)).thenReturn(Optional.empty());
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        GitHubOAuthService service = createService(exchange);
        URI redirect = service.handleCallback("oauth-code-xyz", null);

        assertThat(redirect.toString()).isEqualTo("https://codeguard.vercel.app/?github=connected");

        ArgumentCaptor<User> captor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(captor.capture());
        User saved = captor.getValue();
        assertThat(saved.getGithubId()).isEqualTo(777L);
        assertThat(saved.getUsername()).isEqualTo("octocat");
        assertThat(saved.getGithubAccessToken()).isEqualTo("gho_test_token_123");
        assertThat(saved.getTokenUpdatedAt()).isNotNull();
    }

    @Test
    void handleCallbackRedirectsWithErrorWhenDenied() {
        GitHubOAuthService service = createService(req -> Mono.empty());

        URI redirect = service.handleCallback(null, "access_denied");

        assertThat(redirect.toString()).startsWith("https://codeguard.vercel.app/?github=error");
    }

    @Test
    void getAuthStatusReflectsPersistedUser() {
        when(userRepository.findFirstByGithubAccessTokenIsNotNullOrderByTokenUpdatedAtDesc())
                .thenReturn(Optional.of(User.builder().username("octocat").githubAccessToken("gho_1").build()));

        GitHubAuthStatusResponse status = createService(req -> Mono.empty()).getAuthStatus();

        assertThat(status.connected()).isTrue();
        assertThat(status.username()).isEqualTo("octocat");
    }

    private GitHubOAuthService createService(ExchangeFunction exchange) {
        WebClient client = WebClient.builder().exchangeFunction(exchange).build();
        return new GitHubOAuthService(
                client,
                userRepository,
                "https://github.com",
                "https://api.github.com",
                "client-123",
                "secret-456",
                "https://codeguard-ai-tahv.onrender.com/api/auth/github/callback",
                "https://codeguard.vercel.app/"
        );
    }
}
