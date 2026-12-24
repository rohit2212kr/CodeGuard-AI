package com.codeguard.exception;

import lombok.Getter;
import org.springframework.http.HttpStatus;

/**
 * Thrown when a GitHub OAuth or REST API integration call fails with an actionable error status.
 */
@Getter
public class GitHubIntegrationException extends RuntimeException {

    private final HttpStatus status;

    public GitHubIntegrationException(String message, HttpStatus status) {
        super(message);
        this.status = status;
    }
}
