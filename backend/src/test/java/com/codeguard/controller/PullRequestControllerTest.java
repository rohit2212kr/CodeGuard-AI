package com.codeguard.controller;

import com.codeguard.dto.PullRequestResponse;
import com.codeguard.dto.ReviewFindingResponse;
import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.FindingSource;
import com.codeguard.entity.PrStatus;
import com.codeguard.entity.RuleSeverity;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.service.PullRequestService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(PullRequestController.class)
class PullRequestControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private PullRequestService pullRequestService;

    @Test
    void listPullRequestsReturnsSummariesAndFiltersByRepoId() throws Exception {
        UUID repoId = UUID.randomUUID();
        UUID prId = UUID.randomUUID();
        PullRequestResponse summary = new PullRequestResponse(
                prId, repoId, "octocat/codeguard", 12, "Add review poster",
                "octocat", PrStatus.CHANGES_REQUESTED, 40, 2L, Instant.now()
        );

        when(pullRequestService.listPullRequests(null)).thenReturn(List.of(summary));
        when(pullRequestService.listPullRequests(repoId)).thenReturn(List.of(summary));

        mockMvc.perform(get("/api/pull-requests"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(prId.toString()))
                .andExpect(jsonPath("$[0].prNumber").value(12))
                .andExpect(jsonPath("$[0].overallRiskScore").value(40))
                .andExpect(jsonPath("$[0].findingsCount").value(2));

        mockMvc.perform(get("/api/pull-requests").param("repoId", repoId.toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].repoId").value(repoId.toString()));

        UUID missingRepoId = UUID.randomUUID();
        when(pullRequestService.listPullRequests(missingRepoId))
                .thenThrow(new ResourceNotFoundException("Repository not found: " + missingRepoId));

        mockMvc.perform(get("/api/pull-requests").param("repoId", missingRepoId.toString()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }

    @Test
    void listFindingsForPullRequestReturnsFindingsAnd404WhenMissing() throws Exception {
        UUID prId = UUID.randomUUID();
        UUID findingId = UUID.randomUUID();
        when(pullRequestService.listFindingsForPullRequest(prId)).thenReturn(List.of(
                new ReviewFindingResponse(
                        findingId,
                        "src/Auth.java",
                        19,
                        FindingCategory.SECURITY,
                        RuleSeverity.CRITICAL,
                        FindingSource.REGEX,
                        "Hardcoded secret",
                        "Use env var",
                        false,
                        Instant.now()
                )
        ));

        mockMvc.perform(get("/api/pull-requests/{prId}/findings", prId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].filePath").value("src/Auth.java"))
                .andExpect(jsonPath("$[0].lineNumber").value(19))
                .andExpect(jsonPath("$[0].category").value("SECURITY"))
                .andExpect(jsonPath("$[0].severity").value("CRITICAL"))
                .andExpect(jsonPath("$[0].source").value("REGEX"));

        UUID missingPrId = UUID.randomUUID();
        when(pullRequestService.listFindingsForPullRequest(missingPrId))
                .thenThrow(new ResourceNotFoundException("Pull request not found: " + missingPrId));

        mockMvc.perform(get("/api/pull-requests/{prId}/findings", missingPrId))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.status").value(404));
    }
}
