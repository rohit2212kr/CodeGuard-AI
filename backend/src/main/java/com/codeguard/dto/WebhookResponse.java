package com.codeguard.dto;

import com.codeguard.entity.PrStatus;
import com.fasterxml.jackson.annotation.JsonInclude;

/**
 * Response payload returned by {@code POST /api/webhooks/github}.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public record WebhookResponse(
        String status,
        String message,
        Integer prNumber,
        Integer diffLength,
        Integer riskScore,
        Integer findingsCount,
        PrStatus prStatus
) {

    public static WebhookResponse processed(
            int prNumber,
            int diffLength,
            int riskScore,
            int findingsCount,
            PrStatus prStatus
    ) {
        return new WebhookResponse(
                "PROCESSED",
                "Pull request review completed",
                prNumber,
                diffLength,
                riskScore,
                findingsCount,
                prStatus
        );
    }

    public static WebhookResponse ignored(String message) {
        return new WebhookResponse("IGNORED", message, null, null, null, null, null);
    }
}
