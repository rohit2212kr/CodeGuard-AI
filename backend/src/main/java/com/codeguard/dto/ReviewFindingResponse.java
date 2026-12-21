package com.codeguard.dto;

import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.ReviewFinding;
import com.codeguard.entity.RuleSeverity;

import java.time.Instant;
import java.util.UUID;

/**
 * Finding projection returned by {@code GET /api/pull-requests/{prId}/findings}.
 */
public record ReviewFindingResponse(
        UUID id,
        String filePath,
        Integer lineNumber,
        FindingCategory category,
        RuleSeverity severity,
        FindingSource source,
        String description,
        String suggestedFix,
        Boolean isResolved,
        Instant createdAt
) {

    public static ReviewFindingResponse from(ReviewFinding finding) {
        return new ReviewFindingResponse(
                finding.getId(),
                finding.getFilePath(),
                finding.getLineNumber(),
                finding.getCategory(),
                finding.getSeverity(),
                finding.getSource(),
                finding.getDescription(),
                finding.getSuggestedFix(),
                finding.getIsResolved(),
                finding.getCreatedAt()
        );
    }
}
