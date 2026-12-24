package com.codeguard.controller;

import com.codeguard.dto.GitHubRepoDto;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.exception.GitHubNotConnectedException;
import com.codeguard.service.GitHubRepoSyncService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GitHubReposController.class)
class GitHubReposControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GitHubRepoSyncService gitHubRepoSyncService;

    @Test
    void listReposReturnsGitHubRepoFormatAnd401WhenNotConnected() throws Exception {
        when(gitHubRepoSyncService.listUserRepositories()).thenReturn(List.of(
                new GitHubRepoDto(101L, "octocat/codeguard", true, "https://github.com/octocat/codeguard")
        ));

        mockMvc.perform(get("/api/github/repos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(101))
                .andExpect(jsonPath("$[0].full_name").value("octocat/codeguard"))
                .andExpect(jsonPath("$[0].private").value(true))
                .andExpect(jsonPath("$[0].html_url").value("https://github.com/octocat/codeguard"));

        when(gitHubRepoSyncService.listUserRepositories())
                .thenThrow(new GitHubNotConnectedException("Not connected"));

        mockMvc.perform(get("/api/github/repos"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401));
    }

    @Test
    void connectRepoReturns201AndValidatesBlankFullName() throws Exception {
        UUID repoId = UUID.randomUUID();
        when(gitHubRepoSyncService.connectRepository("octocat/codeguard")).thenReturn(
                new RepositoryResponse(repoId, 101L, "octocat/codeguard", true, Instant.now())
        );

        mockMvc.perform(post("/api/github/repos/connect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"octocat/codeguard\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(repoId.toString()))
                .andExpect(jsonPath("$.fullName").value("octocat/codeguard"));

        mockMvc.perform(post("/api/github/repos/connect")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fullName\":\"\"}"))
                .andExpect(status().isBadRequest());
    }
}
