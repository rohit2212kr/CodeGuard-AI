package com.codeguard.controller;

import com.codeguard.dto.GitHubAuthStatusResponse;
import com.codeguard.service.GitHubOAuthService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.net.URI;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(GitHubAuthController.class)
class GitHubAuthControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private GitHubOAuthService gitHubOAuthService;

    @Test
    void loginRedirectsToGitHubAuthorizeUrl() throws Exception {
        when(gitHubOAuthService.buildAuthorizeUri()).thenReturn(URI.create(
                "https://github.com/login/oauth/authorize?client_id=cid&redirect_uri=https://codeguard-ai-tahv.onrender.com/api/auth/github/callback&scope=repo,admin:repo_hook"
        ));

        mockMvc.perform(get("/api/auth/github/login"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location",
                        "https://github.com/login/oauth/authorize?client_id=cid&redirect_uri=https://codeguard-ai-tahv.onrender.com/api/auth/github/callback&scope=repo,admin:repo_hook"));
    }

    @Test
    void callbackRedirectsToFrontendOnSuccess() throws Exception {
        when(gitHubOAuthService.handleCallback("code123", null))
                .thenReturn(URI.create("http://localhost:5173/?github=connected"));

        mockMvc.perform(get("/api/auth/github/callback").param("code", "code123"))
                .andExpect(status().isFound())
                .andExpect(header().string("Location", "http://localhost:5173/?github=connected"));
    }

    @Test
    void statusReturnsConnectionMetadata() throws Exception {
        when(gitHubOAuthService.getAuthStatus()).thenReturn(new GitHubAuthStatusResponse(true, "octocat"));

        mockMvc.perform(get("/api/auth/github/status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.connected").value(true))
                .andExpect(jsonPath("$.username").value("octocat"));
    }
}
