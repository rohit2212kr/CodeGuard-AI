package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.service.RiskScoringService.RiskAssessment;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class RiskScoringServiceTest {

    private RiskScoringService riskScoringService;

    @BeforeEach
    void setUp() {
        riskScoringService = new RiskScoringService();
    }

    @Test
    void capsScoreAt100AndRequestsChangesForCriticalFindings() {
        List<ReviewFindingDto> findings = List.of(
                finding(RuleSeverity.CRITICAL),
                finding(RuleSeverity.CRITICAL),
                finding(RuleSeverity.HIGH),
                finding(RuleSeverity.MEDIUM)
        );

        RiskAssessment assessment = riskScoringService.assess(findings);

        assertThat(assessment.riskScore()).isEqualTo(100);
        assertThat(assessment.prStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);
    }

    @Test
    void requestsChangesWhenSingleHighFindingEvenBelowScore50() {
        RiskAssessment assessment = riskScoringService.assess(List.of(finding(RuleSeverity.HIGH)));

        assertThat(assessment.riskScore()).isEqualTo(25);
        assertThat(assessment.prStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);
    }

    @Test
    void requestsChangesWhenMediumFindingsReachScore50() {
        List<ReviewFindingDto> fiveMediums = List.of(
                finding(RuleSeverity.MEDIUM),
                finding(RuleSeverity.MEDIUM),
                finding(RuleSeverity.MEDIUM),
                finding(RuleSeverity.MEDIUM),
                finding(RuleSeverity.MEDIUM)
        );

        RiskAssessment assessment = riskScoringService.assess(fiveMediums);

        assertThat(assessment.riskScore()).isEqualTo(50);
        assertThat(assessment.prStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);
    }

    @Test
    void passesWhenOnlyLowOrFewMediumFindingsBelow50() {
        List<ReviewFindingDto> minorFindings = List.of(
                finding(RuleSeverity.MEDIUM),
                finding(RuleSeverity.LOW),
                finding(RuleSeverity.LOW)
        );

        RiskAssessment assessment = riskScoringService.assess(minorFindings);

        assertThat(assessment.riskScore()).isEqualTo(16);
        assertThat(assessment.prStatus()).isEqualTo(PrStatus.PASSED);
    }

    @Test
    void passesWithZeroScoreWhenNoFindings() {
        RiskAssessment assessment = riskScoringService.assess(List.of());

        assertThat(assessment.riskScore()).isZero();
        assertThat(assessment.prStatus()).isEqualTo(PrStatus.PASSED);
    }

    private ReviewFindingDto finding(RuleSeverity severity) {
        return new ReviewFindingDto(
                "App.java",
                10,
                FindingCategory.SECURITY,
                severity,
                FindingSource.REGEX,
                "Issue",
                "Fix"
        );
    }
}
