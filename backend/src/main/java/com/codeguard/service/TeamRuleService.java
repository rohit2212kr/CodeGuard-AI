package com.codeguard.service;

import com.codeguard.dto.CreateTeamRuleRequest;
import com.codeguard.dto.TeamRuleResponse;
import com.codeguard.entity.Repository;
import com.codeguard.entity.TeamRule;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.repository.TeamRuleRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;
import java.util.UUID;

/**
 * Application service for managing repository-specific review rules.
 */
@Service
@RequiredArgsConstructor
public class TeamRuleService {

    private static final int MAX_RULE_NAME_LENGTH = 255;

    private final TeamRuleRepository teamRuleRepository;
    private final RepositoryRepository repositoryRepository;

    @Transactional(readOnly = true)
    public List<TeamRuleResponse> listRulesForRepository(UUID repoId) {
        if (!repositoryRepository.existsById(repoId)) {
            throw new ResourceNotFoundException("Repository not found: " + repoId);
        }
        return teamRuleRepository.findByRepositoryId(repoId).stream()
                .map(TeamRuleResponse::from)
                .toList();
    }

    @Transactional
    public TeamRuleResponse createRule(UUID repoId, CreateTeamRuleRequest request) {
        Repository repository = repositoryRepository.findById(repoId)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found: " + repoId));

        String rawName = StringUtils.hasText(request.ruleName())
                ? request.ruleName().trim()
                : request.ruleText().trim();
        String ruleName = rawName.length() > MAX_RULE_NAME_LENGTH
                ? rawName.substring(0, MAX_RULE_NAME_LENGTH)
                : rawName;

        String description = StringUtils.hasText(request.description())
                ? request.description().trim()
                : (StringUtils.hasText(request.ruleText()) ? request.ruleText().trim() : null);

        TeamRule rule = TeamRule.builder()
                .repository(repository)
                .ruleName(ruleName)
                .description(description)
                .severity(request.severity())
                .isEnabled(request.isEnabled() != null ? request.isEnabled() : Boolean.TRUE)
                .build();

        return TeamRuleResponse.from(teamRuleRepository.save(rule));
    }

    @Transactional
    public TeamRuleResponse toggleRule(UUID ruleId) {
        TeamRule rule = teamRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException("Team rule not found: " + ruleId));
        rule.setIsEnabled(!Boolean.TRUE.equals(rule.getIsEnabled()));
        return TeamRuleResponse.from(teamRuleRepository.save(rule));
    }

    @Transactional
    public void deleteRule(UUID ruleId) {
        if (!teamRuleRepository.existsById(ruleId)) {
            throw new ResourceNotFoundException("Team rule not found: " + ruleId);
        }
        teamRuleRepository.deleteById(ruleId);
    }
}
