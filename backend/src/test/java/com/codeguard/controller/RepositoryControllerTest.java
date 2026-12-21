package com.codeguard.controller;

import com.codeguard.dto.RepositoryResponse;
import com.codeguard.exception.DuplicateResourceException;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.service.RepositoryService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(RepositoryController.class)
class RepositoryControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private RepositoryService repositoryService;

    @Test
    void listRepositoriesReturnsRepositoriesWithoutSecret() throws Exception {
        UUID repoId = UUID.randomUUID();
        when(repositoryService.listRepositories()).thenReturn(List.of(
                new RepositoryResponse(repoId, 12345L, "octocat/codeguard", true, Instant.now())
        ));

        mockMvc.perform(get("/api/repositories"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(repoId.toString()))
                .andExpect(jsonPath("$[0].githubRepoId").value(12345))
                .andExpect(jsonPath("$[0].fullName").value("octocat/codeguard"))
                .andExpect(jsonPath("$[0].isActive").value(true))
                .andExpect(jsonPath("$[0].webhookSecret").doesNotExist());
    }

    @Test
    void createRepositoryReturns201Created() throws Exception {
        UUID repoId = UUID.randomUUID();
        when(repositoryService.createRepository(any())).thenReturn(
                new RepositoryResponse(repoId, 999L, "octocat/new-repo", true, Instant.now())
        );

        String body = """
                {
                  "githubRepoId": 999,
                  "fullName": "octocat/new-repo",
                  "webhookSecret": "secret-123",
                  "isActive": true
                }
                """;

        mockMvc.perform(post("/api/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(repoId.toString()))
                .andExpect(jsonPath("$.fullName").value("octocat/new-repo"))
                .andExpect(jsonPath("$.webhookSecret").doesNotExist());
    }

    @Test
    void createRepositoryReturns409OnDuplicate() throws Exception {
        when(repositoryService.createRepository(any()))
                .thenThrow(new DuplicateResourceException("Repository already registered"));

        String body = """
                {
                  "githubRepoId": 999,
                  "fullName": "octocat/dup-repo"
                }
                """;

        mockMvc.perform(post("/api/repositories")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void toggleRepositoryReturns200And404WhenMissing() throws Exception {
        UUID repoId = UUID.randomUUID();
        when(repositoryService.toggleRepository(repoId)).thenReturn(
                new RepositoryResponse(repoId, 123L, "octocat/codeguard", false, Instant.now())
        );

        mockMvc.perform(patch("/api/repositories/{id}/toggle", repoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isActive").value(false));

        UUID missingId = UUID.randomUUID();
        when(repositoryService.toggleRepository(missingId))
                .thenThrow(new ResourceNotFoundException("Repository not found: " + missingId));

        mockMvc.perform(patch("/api/repositories/{id}/toggle", missingId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void corsAllowsReactDevOrigin() throws Exception {
        mockMvc.perform(options("/api/repositories")
                        .header("Origin", "http://localhost:5173")
                        .header("Access-Control-Request-Method", "POST"))
                .andExpect(status().isOk())
                .andExpect(header().string("Access-Control-Allow-Origin", "http://localhost:5173"));
    }
}
