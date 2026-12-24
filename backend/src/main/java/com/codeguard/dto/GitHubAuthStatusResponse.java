package com.codeguard.dto;

/**
 * Reports whether a GitHub OAuth connection is available for importing repositories.
 */
public record GitHubAuthStatusResponse(boolean connected, String username) {
}
