package com.codeguard.service;

import com.codeguard.dto.GitHubRepoDto;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.entity.Repository;
import com.codeguard.entity.User;
import com.codeguard.exception.GitHubNotConnectedException;
import com.codeguard.repository.RepositoryRepository;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.buffer.DataBuffer;
import org.springframework.core.io.buffer.DataBufferUtils;
import org.springframework.core.io.buffer.DefaultDataBufferFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.reactive.ClientHttpConnector;
import org.springframework.http.client.reactive.ClientHttpRequest;
import org.springframework.http.client.reactive.ClientHttpRequestDecorator;
import org.springframework.http.client.reactive.ClientHttpResponse;
import org.springframework.mock.http.client.reactive.MockClientHttpRequest;
import org.springframework.mock.http.client.reactive.MockClientHttpResponse;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Function;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class GitHubRepoSyncServiceTest {

    private final ObjectMapper objectMapper = new ObjectMapper();

    @Mock
    private GitHubOAuthService gitHubOAuthService;

    @Mock
    private RepositoryRepository repositoryRepository;

    @Test
    void listUserRepositoriesCallsGitHubWithUserToken() {
        User user = User.builder().id(UUID.randomUUID()).username("octocat").githubAccessToken("gho_user_token").build();
        when(gitHubOAuthService.getConnectedUser()).thenReturn(user);

        WebClient webClient = WebClient.builder()
                .exchangeFunction(req -> {
                    assertThat(req.url().toString()).isEqualTo("https://api.github.com/user/repos?sort=updated&per_page=100");
                    assertThat(req.headers().getFirst(HttpHeaders.AUTHORIZATION)).isEqualTo("Bearer gho_user_token");
                    return Mono.just(ClientResponse.create(HttpStatus.OK)
                            .header(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE)
                            .body("[{\"id\":42,\"full_name\":\"octocat/hello\",\"private\":true,\"html_url\":\"https://github.com/octocat/hello\"}]")
                            .build());
                })
                .build();

        GitHubRepoSyncService service = new GitHubRepoSyncService(
                webClient,
                gitHubOAuthService,
                repositoryRepository,
                "https://api.github.com",
                "https://codeguard-ai-tahv.onrender.com/api/webhooks/github",
                ""
        );

        List<GitHubRepoDto> repos = service.listUserRepositories();

        assertThat(repos).hasSize(1);
        assertThat(repos.get(0).id()).isEqualTo(42L);
        assertThat(repos.get(0).fullName()).isEqualTo("octocat/hello");
        assertThat(repos.get(0).isPrivate()).isTrue();
    }

    @Test
    void connectRepositoryInstallsWebhookAndPersistsRepo() throws Exception {
        User user = User.builder().id(UUID.randomUUID()).username("octocat").githubAccessToken("gho_user_token").build();
        when(gitHubOAuthService.getConnectedUser()).thenReturn(user);
        when(repositoryRepository.findByGithubRepoId(555L)).thenReturn(Optional.empty());
        when(repositoryRepository.save(any(Repository.class))).thenAnswer(inv -> {
            Repository r = inv.getArgument(0);
            r.setId(UUID.randomUUID());
            return r;
        });

        AtomicReference<String> hookBody = new AtomicReference<>();
        ClientHttpConnector connector = (method, uri, requestCallback) -> {
            MockClientHttpRequest mockReq = new MockClientHttpRequest(method, uri);
            ClientHttpRequestDecorator decorator = new ClientHttpRequestDecorator(mockReq) {
                @Override
                public Mono<Void> writeWith(org.reactivestreams.Publisher<? extends DataBuffer> body) {
                    return DataBufferUtils.join(body)
                            .doOnNext(buf -> {
                                byte[] bytes = new byte[buf.readableByteCount()];
                                buf.read(bytes);
                                DataBufferUtils.release(buf);
                                hookBody.set(new String(bytes, StandardCharsets.UTF_8));
                            })
                            .then();
                }
            };
            return requestCallback.apply(decorator).then(Mono.fromSupplier(() -> {
                if (method == HttpMethod.GET && uri.toString().equals("https://api.github.com/repos/octocat/codeguard")) {
                    MockClientHttpResponse res = new MockClientHttpResponse(HttpStatus.OK);
                    res.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                    res.setBody(Mono.just(new DefaultDataBufferFactory().wrap(
                            "{\"id\":555,\"full_name\":\"octocat/codeguard\",\"private\":false,\"html_url\":\"https://github.com/octocat/codeguard\"}"
                                    .getBytes(StandardCharsets.UTF_8))));
                    return res;
                }
                if (method == HttpMethod.POST && uri.toString().equals("https://api.github.com/repos/octocat/codeguard/hooks")) {
                    MockClientHttpResponse res = new MockClientHttpResponse(HttpStatus.CREATED);
                    res.getHeaders().add(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
                    res.setBody(Mono.just(new DefaultDataBufferFactory().wrap("{\"id\":9001}".getBytes(StandardCharsets.UTF_8))));
                    return res;
                }
                throw new AssertionError("Unexpected HTTP call: " + method + " " + uri);
            }));
        };

        WebClient webClient = WebClient.builder().clientConnector(connector).build();
        GitHubRepoSyncService service = new GitHubRepoSyncService(
                webClient,
                gitHubOAuthService,
                repositoryRepository,
                "https://api.github.com",
                "https://codeguard-ai-tahv.onrender.com/api/webhooks/github",
                "existing-secret-key"
        );

        RepositoryResponse response = service.connectRepository("octocat/codeguard");

        assertThat(response.githubRepoId()).isEqualTo(555L);
        assertThat(response.fullName()).isEqualTo("octocat/codeguard");
        assertThat(response.isActive()).isTrue();

        JsonNode hookJson = objectMapper.readTree(hookBody.get());
        assertThat(hookJson.get("events").get(0).asText()).isEqualTo("pull_request");
        assertThat(hookJson.get("config").get("url").asText())
                .isEqualTo("https://codeguard-ai-tahv.onrender.com/api/webhooks/github");
        assertThat(hookJson.get("config").get("content_type").asText()).isEqualTo("json");
        assertThat(hookJson.get("config").get("secret").asText()).isEqualTo("existing-secret-key");

        ArgumentCaptor<Repository> repoCaptor = ArgumentCaptor.forClass(Repository.class);
        verify(repositoryRepository).save(repoCaptor.capture());
        assertThat(repoCaptor.getValue().getWebhookSecret()).isEqualTo("existing-secret-key");
    }

    @Test
    void connectRepositoryThrowsWhenGitHubNotConnected() {
        when(gitHubOAuthService.getConnectedUser())
                .thenThrow(new GitHubNotConnectedException("Not connected"));

        GitHubRepoSyncService service = new GitHubRepoSyncService(
                WebClient.builder().build(),
                gitHubOAuthService,
                repositoryRepository,
                "https://api.github.com",
                "https://codeguard-ai-tahv.onrender.com/api/webhooks/github",
                ""
        );

        assertThatThrownBy(() -> service.connectRepository("octocat/codeguard"))
                .isInstanceOf(GitHubNotConnectedException.class);
    }
}
