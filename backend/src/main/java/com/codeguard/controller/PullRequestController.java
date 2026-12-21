package com.codeguard.controller;

import com.codeguard.dto.PullRequestResponse;
import com.codeguard.dto.ReviewFindingResponse;
import com.codeguard.service.PullRequestService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Dashboard REST endpoints for viewing pull request review summaries and findings.
 */
@RestController
@RequestMapping("/api/pull-requests")
@RequiredArgsConstructor
public class PullRequestController {

    private final PullRequestService pullRequestService;

    @GetMapping
    public ResponseEntity<List<PullRequestResponse>> listPullRequests(
            @RequestParam(value = "repoId", required = false) UUID repoId
    ) {
        return ResponseEntity.ok(pullRequestService.listPullRequests(repoId));
    }

    @GetMapping("/{prId}/findings")
    public ResponseEntity<List<ReviewFindingResponse>> listFindings(@PathVariable UUID prId) {
        return ResponseEntity.ok(pullRequestService.listFindingsForPullRequest(prId));
    }
}
