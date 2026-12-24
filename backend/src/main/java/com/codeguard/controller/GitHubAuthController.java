package com.codeguard.controller;

import com.codeguard.dto.GitHubAuthStatusResponse;
import com.codeguard.service.GitHubOAuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;

/**
 * Handles GitHub OAuth login redirects, callback token exchanges, and connection status checks.
 */
@RestController
@RequestMapping("/api/auth/github")
@RequiredArgsConstructor
public class GitHubAuthController {

    private final GitHubOAuthService gitHubOAuthService;

    @GetMapping("/login")
    public ResponseEntity<Void> login() {
        URI authorizeUri = gitHubOAuthService.buildAuthorizeUri();
        return ResponseEntity.status(HttpStatus.FOUND).location(authorizeUri).build();
    }

    @GetMapping("/callback")
    public ResponseEntity<Void> callback(
            @RequestParam(value = "code", required = false) String code,
            @RequestParam(value = "error", required = false) String error
    ) {
        URI redirectUri = gitHubOAuthService.handleCallback(code, error);
        return ResponseEntity.status(HttpStatus.FOUND).location(redirectUri).build();
    }

    @GetMapping("/status")
    public ResponseEntity<GitHubAuthStatusResponse> status() {
        return ResponseEntity.ok(gitHubOAuthService.getAuthStatus());
    }
}
