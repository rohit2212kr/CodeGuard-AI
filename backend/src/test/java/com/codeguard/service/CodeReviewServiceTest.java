package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.Repository;
import com.codeguard.entity.ReviewFinding;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.entity.TeamRule;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.ReviewFindingRepository;
import com.codeguard.repository.TeamRuleRepository;
import com.codeguard.service.CodeReviewService.ReviewSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CodeReviewServiceTest {

    @Mock
    private GeminiReviewService geminiReviewService;

    @Mock
    private TeamRuleRepository teamRuleRepository;

    @Mock
    private ReviewFindingRepository reviewFindingRepository;

    @Mock
    private PullRequestRepository pullRequestRepository;

    private CodeReviewService codeReviewService;

    @BeforeEach
    void setUp() {
        codeReviewService = new CodeReviewService(
                new DiffParserService(),
                new RegexScannerService(),
                geminiReviewService,
                new RiskScoringService(),
                teamRuleRepository,
                reviewFindingRepository,
                pullRequestRepository
        );
    }

    @Test
    void orchestratesRegexAndAiReviewDeletesStaleFindingsAndUpdatesPullRequest() {
        UUID repoId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        Repository repo = Repository.builder()
                .id(repoId)
                .githubRepoId(1L)
                .fullName("octocat/codeguard")
                .build();
        PullRequest pr = PullRequest.builder()
                .id(prId)
                .repository(repo)
                .prNumber(9)
                .title("Add auth")
                .author("octocat")
                .headSha("abc")
                .status(PrStatus.PENDING)
                .build();

        String rawDiff = """
                diff --git a/src/Auth.java b/src/Auth.java
                --- a/src/Auth.java
                +++ b/src/Auth.java
                @@ -1,1 +1,2 @@
                 public class Auth {
                +    String password = "hardcodedPassword";
                """;

        TeamRule activeRule = TeamRule.builder()
                .ruleName("Validate inputs")
                .severity(RuleSeverity.MEDIUM)
                .isEnabled(true)
                .build();
        ReviewFindingDto aiFinding = new ReviewFindingDto(
                "src/Auth.java",
                2,
                FindingCategory.STYLE,
                RuleSeverity.LOW,
                FindingSource.AI,
                "Consider making field private",
                "Add private modifier"
        );

        when(pullRequestRepository.findById(prId)).thenReturn(Optional.of(pr));
        when(teamRuleRepository.findByRepositoryIdAndIsEnabledTrue(repoId)).thenReturn(List.of(activeRule));
        when(geminiReviewService.reviewDiff(eq(rawDiff), eq(List.of(activeRule)))).thenReturn(List.of(aiFinding));
        when(pullRequestRepository.save(any(PullRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewSummary summary = codeReviewService.reviewPullRequest(pr, rawDiff);

        assertThat(summary.findingsCount()).isEqualTo(2);
        assertThat(summary.riskScore()).isEqualTo(28); // HIGH (25) + LOW (3)
        assertThat(summary.prStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);

        verify(reviewFindingRepository).deleteByPullRequestId(prId);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ReviewFinding>> findingsCaptor = ArgumentCaptor.forClass(List.class);
        verify(reviewFindingRepository).saveAll(findingsCaptor.capture());
        assertThat(findingsCaptor.getValue()).hasSize(2);
        assertThat(pr.getOverallRiskScore()).isEqualTo(28);
        assertThat(pr.getStatus()).isEqualTo(PrStatus.CHANGES_REQUESTED);
        verify(pullRequestRepository).save(pr);
    }

    @Test
    void avoidsTouchingLazyRepositoryAssociationWhenExplicitRepoMetadataProvided() {
        UUID repoId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        PullRequest detachedPr = PullRequest.builder()
                .id(prId)
                .repository(null) // Explicitly verify Repository proxy is never accessed
                .prNumber(12)
                .title("Sync commit")
                .author("octocat")
                .headSha("def")
                .status(PrStatus.PENDING)
                .build();

        when(pullRequestRepository.findById(prId)).thenReturn(Optional.of(detachedPr));
        when(teamRuleRepository.findByRepositoryIdAndIsEnabledTrue(repoId)).thenReturn(List.of());
        when(geminiReviewService.reviewDiff(eq("+int x = 1;"), eq(List.of()))).thenReturn(List.of());
        when(pullRequestRepository.save(any(PullRequest.class))).thenAnswer(inv -> inv.getArgument(0));

        ReviewSummary summary = codeReviewService.reviewPullRequest(
                detachedPr, repoId, "octocat/codeguard", "+int x = 1;"
        );

        assertThat(summary.findingsCount()).isZero();
        assertThat(summary.prStatus()).isEqualTo(PrStatus.PASSED);
    }
}
