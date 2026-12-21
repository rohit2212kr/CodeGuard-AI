package com.codeguard.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Lightweight health check endpoint for uptime probes and phase verification.
 */
@RestController
@RequestMapping("/api")
public class HealthController {

    /**
     * Returns basic service availability metadata.
     */
    @GetMapping("/health")
    public ResponseEntity<HealthResponse> health() {
        return ResponseEntity.ok(new HealthResponse("UP", "codeguard-ai"));
    }

    public record HealthResponse(String status, String service) {
    }
}
