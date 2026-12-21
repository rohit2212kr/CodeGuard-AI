package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.RuleSeverity;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

/**
 * Computes normalized PR risk scores (0-100) and review verdict statuses from scan findings.
 */
@Service
public class RiskScoringService {

    private static final int MAX_RISK_SCORE = 100;
    private static final int SCORE_THRESHOLD_CHANGES_REQUESTED = 50;

    private static final Map<RuleSeverity, Integer> SEVERITY_WEIGHTS = Map.of(
            RuleSeverity.CRITICAL, 40,
            RuleSeverity.HIGH, 25,
            RuleSeverity.MEDIUM, 10,
            RuleSeverity.LOW, 3
    );

    /**
     * Calculates both the capped risk score and the resulting {@link PrStatus}.
     */
    public RiskAssessment assess(List<ReviewFindingDto> findings) {
        int score = calculateRiskScore(findings);
        PrStatus status = determinePrStatus(findings, score);
        return new RiskAssessment(score, status);
    }

    /**
     * Sums weighted severity points across findings and caps the score at 100.
     */
    public int calculateRiskScore(List<ReviewFindingDto> findings) {
        if (findings == null || findings.isEmpty()) {
            return 0;
        }

        int total = 0;
        for (ReviewFindingDto finding : findings) {
            if (finding != null && finding.severity() != null) {
                total += SEVERITY_WEIGHTS.getOrDefault(finding.severity(), 0);
            }
        }
        return Math.min(MAX_RISK_SCORE, total);
    }

    /**
     * Returns {@code CHANGES_REQUESTED} if any finding is CRITICAL/HIGH or score &gt;= 50; otherwise {@code PASSED}.
     */
    public PrStatus determinePrStatus(List<ReviewFindingDto> findings, int riskScore) {
        if (riskScore >= SCORE_THRESHOLD_CHANGES_REQUESTED) {
            return PrStatus.CHANGES_REQUESTED;
        }
        if (findings != null) {
            boolean hasBlockingSeverity = findings.stream()
                    .anyMatch(f -> f != null && (f.severity() == RuleSeverity.CRITICAL || f.severity() == RuleSeverity.HIGH));
            if (hasBlockingSeverity) {
                return PrStatus.CHANGES_REQUESTED;
            }
        }
        return PrStatus.PASSED;
    }

    public record RiskAssessment(int riskScore, PrStatus prStatus) {
    }
}
