package com.codeguard.dto;

import com.codeguard.entity.RuleSeverity;
import com.codeguard.entity.TeamRule;
import org.springframework.util.StringUtils;

import java.time.Instant;
import java.util.UUID;

/**
 * Team rule projection returned to the dashboard API.
 */
public record TeamRuleResponse(
        UUID id,
        UUID repoId,
        String ruleName,
        String ruleText,
        String description,
        RuleSeverity severity,
        Boolean isEnabled,
        Instant createdAt
) {

    public static TeamRuleResponse from(TeamRule rule) {
        String text = StringUtils.hasText(rule.getDescription())
                ? rule.getDescription()
                : rule.getRuleName();
        return new TeamRuleResponse(
                rule.getId(),
                rule.getRepository().getId(),
                rule.getRuleName(),
                text,
                rule.getDescription(),
                rule.getSeverity(),
                rule.getIsEnabled(),
                rule.getCreatedAt()
        );
    }
}
