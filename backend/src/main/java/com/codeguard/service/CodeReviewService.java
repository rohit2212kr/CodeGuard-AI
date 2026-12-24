package com.codeguard.service;

import com.codeguard.dto.ReviewFindingDto;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import com.codeguard.entity.ReviewFinding;
import com.codeguard.entity.TeamRule;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.ReviewFindingRepository;
import com.codeguard.repository.TeamRuleRepository;
import com.codeguard.service.DiffParserService.ParsedDiffLine;
import com.codeguard.service.RiskScoringService.RiskAssessment;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Orchestrates the hybrid PR code review pipeline (Regex + Gemini AI), persistence, and risk scoring.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CodeReviewService {

    private final DiffParserService diffParserService;
    private final RegexScannerService regexScannerService;
    private final GeminiReviewService geminiReviewService;
    private final RiskScoringService riskScoringService;
    private final TeamRuleRepository teamRuleRepository;
    private final ReviewFindingRepository reviewFindingRepository;
    private final PullRequestRepository pullRequestRepository;

    /**
     * Scans a pull request diff, replaces any previous findings, and updates the PR's risk score and status.
     */
    @Transactional
    public ReviewSummary reviewPullRequest(PullRequest pullRequest, String rawDiff) {
        return reviewPullRequest(
                pullRequest,
                pullRequest.getRepository().getId(),
                pullRequest.getRepository().getFullName(),
                rawDiff
        );
    }

    /**
     * Scans a pull request diff using explicit repository metadata so detached lazy proxies are never accessed.
     */
    @Transactional
    public ReviewSummary reviewPullRequest(
            PullRequest pullRequest,
            UUID repoId,
            String repoFullName,
            String rawDiff
    ) {
        PullRequest managedPr = pullRequest.getId() != null
                ? pullRequestRepository.findById(pullRequest.getId()).orElse(pullRequest)
                : pullRequest;

        List<ParsedDiffLine> addedLines = diffParserService.parseAddedLines(rawDiff);
        List<ReviewFindingDto> regexFindings = regexScannerService.scan(addedLines);

        List<TeamRule> activeRules = teamRuleRepository.findByRepositoryIdAndIsEnabledTrue(repoId);
        List<ReviewFindingDto> aiFindings = geminiReviewService.reviewDiff(rawDiff, activeRules);

        List<ReviewFindingDto> mergedFindings = mergeFindings(regexFindings, aiFindings);

        if (managedPr.getId() != null) {
            reviewFindingRepository.deleteByPullRequestId(managedPr.getId());
        }

        if (!mergedFindings.isEmpty()) {
            List<ReviewFinding> entities = mergedFindings.stream()
                    .map(dto -> toEntity(managedPr, dto))
                    .toList();
            reviewFindingRepository.saveAll(entities);
        }

        RiskAssessment assessment = riskScoringService.assess(mergedFindings);
        managedPr.setOverallRiskScore(assessment.riskScore());
        managedPr.setStatus(assessment.prStatus());
        pullRequestRepository.save(managedPr);

        log.info("Completed review for {} PR #{}: regexFindings={}, aiFindings={}, totalFindings={}, riskScore={}, status={}",
                repoFullName,
                managedPr.getPrNumber(),
                regexFindings.size(),
                aiFindings.size(),
                mergedFindings.size(),
                assessment.riskScore(),
                assessment.prStatus());

        return new ReviewSummary(
                mergedFindings.size(),
                assessment.riskScore(),
                assessment.prStatus(),
                mergedFindings
        );
    }

    private List<ReviewFindingDto> mergeFindings(
            List<ReviewFindingDto> regexFindings,
            List<ReviewFindingDto> aiFindings
    ) {
        Map<String, ReviewFindingDto> unique = new LinkedHashMap<>();
        addAllUnique(unique, regexFindings);
        addAllUnique(unique, aiFindings);
        return new ArrayList<>(unique.values());
    }

    private void addAllUnique(Map<String, ReviewFindingDto> unique, List<ReviewFindingDto> findings) {
        if (findings == null) {
            return;
        }
        for (ReviewFindingDto dto : findings) {
            String key = dto.filePath() + "|" + dto.lineNumber() + "|" + dto.category() + "|" + dto.description();
            unique.putIfAbsent(key, dto);
        }
    }

    private ReviewFinding toEntity(PullRequest pullRequest, ReviewFindingDto dto) {
        return ReviewFinding.builder()
                .pullRequest(pullRequest)
                .filePath(dto.filePath())
                .lineNumber(dto.lineNumber())
                .category(dto.category())
                .severity(dto.severity())
                .source(dto.source())
                .description(dto.description())
                .suggestedFix(dto.suggestedFix())
                .isResolved(false)
                .build();
    }

    public record ReviewSummary(
            int findingsCount,
            int riskScore,
            PrStatus prStatus,
            List<ReviewFindingDto> findings
    ) {
        public ReviewSummary(int findingsCount, int riskScore, PrStatus prStatus) {
            this(findingsCount, riskScore, prStatus, List.of());
        }
    }
}
