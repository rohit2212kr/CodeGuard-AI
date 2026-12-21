package com.codeguard.controller;

import com.codeguard.dto.CreateTeamRuleRequest;
import com.codeguard.dto.TeamRuleResponse;
import com.codeguard.service.TeamRuleService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Dashboard REST endpoints for managing custom repository team rules.
 */
@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class TeamRuleController {

    private final TeamRuleService teamRuleService;

    @GetMapping("/repositories/{repoId}/rules")
    public ResponseEntity<List<TeamRuleResponse>> listRules(@PathVariable UUID repoId) {
        return ResponseEntity.ok(teamRuleService.listRulesForRepository(repoId));
    }

    @PostMapping("/repositories/{repoId}/rules")
    public ResponseEntity<TeamRuleResponse> createRule(
            @PathVariable UUID repoId,
            @Valid @RequestBody CreateTeamRuleRequest request
    ) {
        return ResponseEntity.status(HttpStatus.CREATED).body(teamRuleService.createRule(repoId, request));
    }

    @PatchMapping("/rules/{ruleId}/toggle")
    public ResponseEntity<TeamRuleResponse> toggleRule(@PathVariable UUID ruleId) {
        return ResponseEntity.ok(teamRuleService.toggleRule(ruleId));
    }

    @DeleteMapping("/rules/{ruleId}")
    public ResponseEntity<Void> deleteRule(@PathVariable UUID ruleId) {
        teamRuleService.deleteRule(ruleId);
        return ResponseEntity.noContent().build();
    }
}
