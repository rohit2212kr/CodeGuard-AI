package com.codeguard.controller;

import com.codeguard.dto.ConnectGitHubRepoRequest;
import com.codeguard.dto.GitHubRepoDto;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.service.GitHubRepoSyncService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Lists GitHub repositories for an authorized user and automatically provisions webhooks.
 */
@RestController
@RequestMapping("/api/github/repos")
@RequiredArgsConstructor
public class GitHubReposController {

    private final GitHubRepoSyncService gitHubRepoSyncService;

    @GetMapping
    public ResponseEntity<List<GitHubRepoDto>> listGitHubRepositories() {
        return ResponseEntity.ok(gitHubRepoSyncService.listUserRepositories());
    }

    @PostMapping("/connect")
    public ResponseEntity<RepositoryResponse> connectGitHubRepository(
            @Valid @RequestBody ConnectGitHubRepoRequest request
    ) {
        RepositoryResponse connected = gitHubRepoSyncService.connectRepository(request.fullName());
        return ResponseEntity.status(HttpStatus.CREATED).body(connected);
    }
}
