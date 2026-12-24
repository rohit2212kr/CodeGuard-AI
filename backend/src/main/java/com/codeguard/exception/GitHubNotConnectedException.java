package com.codeguard.exception;

/**
 * Thrown when a GitHub OAuth-backed endpoint is called without a connected GitHub access token.
 */
public class GitHubNotConnectedException extends RuntimeException {

    public GitHubNotConnectedException(String message) {
        super(message);
    }
}
