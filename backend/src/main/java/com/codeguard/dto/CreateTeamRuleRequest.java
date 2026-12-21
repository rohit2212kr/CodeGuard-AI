package com.codeguard.dto;

import com.codeguard.entity.RuleSeverity;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotNull;
import org.springframework.util.StringUtils;

/**
 * Request payload to create a repository-specific team rule.
 */
public record CreateTeamRuleRequest(
        String ruleText,
        String ruleName,
        String description,
        @NotNull(message = "severity is required") RuleSeverity severity,
        Boolean isEnabled
) {

    @AssertTrue(message = "ruleText or ruleName must not be blank")
    public boolean isRuleContentPresent() {
        return StringUtils.hasText(ruleText) || StringUtils.hasText(ruleName);
    }
}
