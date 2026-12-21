package com.codeguard.controller;

import com.codeguard.dto.TeamRuleResponse;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.service.TeamRuleService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(TeamRuleController.class)
class TeamRuleControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TeamRuleService teamRuleService;

    @Test
    void listRulesReturnsRulesAnd404WhenRepoMissing() throws Exception {
        UUID repoId = UUID.randomUUID();
        UUID ruleId = UUID.randomUUID();
        when(teamRuleService.listRulesForRepository(repoId)).thenReturn(List.of(
                new TeamRuleResponse(ruleId, repoId, "No System.out", "No System.out", "No System.out",
                        RuleSeverity.LOW, true, Instant.now())
        ));

        mockMvc.perform(get("/api/repositories/{repoId}/rules", repoId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(ruleId.toString()))
                .andExpect(jsonPath("$[0].ruleText").value("No System.out"))
                .andExpect(jsonPath("$[0].severity").value("LOW"));

        UUID missingRepoId = UUID.randomUUID();
        when(teamRuleService.listRulesForRepository(missingRepoId))
                .thenThrow(new ResourceNotFoundException("Repository not found: " + missingRepoId));

        mockMvc.perform(get("/api/repositories/{repoId}/rules", missingRepoId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void createRuleReturns201CreatedAndValidatesBlankRule() throws Exception {
        UUID repoId = UUID.randomUUID();
        UUID ruleId = UUID.randomUUID();
        when(teamRuleService.createRule(eq(repoId), any())).thenReturn(
                new TeamRuleResponse(ruleId, repoId, "Require tests", "Require tests", "Require tests",
                        RuleSeverity.HIGH, true, Instant.now())
        );

        String validBody = """
                {
                  "ruleText": "Require tests",
                  "severity": "HIGH",
                  "isEnabled": true
                }
                """;

        mockMvc.perform(post("/api/repositories/{repoId}/rules", repoId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(ruleId.toString()))
                .andExpect(jsonPath("$.severity").value("HIGH"));

        String invalidBody = """
                {
                  "ruleText": "  ",
                  "severity": "HIGH"
                }
                """;

        mockMvc.perform(post("/api/repositories/{repoId}/rules", repoId)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidBody))
                .andExpect(status().isBadRequest());
    }

    @Test
    void toggleRuleAndDeleteRuleHandleSuccessAnd404() throws Exception {
        UUID ruleId = UUID.randomUUID();
        UUID repoId = UUID.randomUUID();
        when(teamRuleService.toggleRule(ruleId)).thenReturn(
                new TeamRuleResponse(ruleId, repoId, "Rule", "Rule", "Rule",
                        RuleSeverity.MEDIUM, false, Instant.now())
        );

        mockMvc.perform(patch("/api/rules/{ruleId}/toggle", ruleId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isEnabled").value(false));

        doNothing().when(teamRuleService).deleteRule(ruleId);
        mockMvc.perform(delete("/api/rules/{ruleId}", ruleId))
                .andExpect(status().isNoContent());

        UUID missingRuleId = UUID.randomUUID();
        doThrow(new ResourceNotFoundException("Team rule not found: " + missingRuleId))
                .when(teamRuleService).deleteRule(missingRuleId);

        mockMvc.perform(delete("/api/rules/{ruleId}", missingRuleId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
