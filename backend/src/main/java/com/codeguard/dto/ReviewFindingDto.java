package com.codeguard.dto;

import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.RuleSeverity;

/**
 * Scanner-agnostic review finding representation produced by regex and AI analyzers.
 */
public record ReviewFindingDto(
        String filePath,
        Integer lineNumber,
        FindingCategory category,
        RuleSeverity severity,
        FindingSource source,
        String description,
        String suggestedFix
) {
}
