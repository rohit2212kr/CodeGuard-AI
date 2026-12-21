package com.codeguard.controller;

import com.codeguard.dto.WebhookResponse;
import com.codeguard.service.WebhookService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Receives inbound GitHub webhook events for automated pull request analysis.
 */
@RestController
@RequestMapping("/api/webhooks")
@RequiredArgsConstructor
public class WebhookController {

    private final WebhookService webhookService;

    /**
     * Handles GitHub webhook deliveries using the raw payload for exact HMAC verification.
     */
    @PostMapping("/github")
    public ResponseEntity<WebhookResponse> handleGitHubWebhook(
            @RequestBody(required = false) String rawPayload,
            @RequestHeader(value = "X-GitHub-Event", required = false) String eventType,
            @RequestHeader(value = "X-Hub-Signature-256", required = false) String signature
    ) {
        WebhookResponse response = webhookService.handleGitHubWebhook(rawPayload, eventType, signature);
        return ResponseEntity.ok(response);
    }
}
