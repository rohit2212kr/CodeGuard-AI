package com.codeguard.service;

import com.codeguard.dto.PullRequestResponse;
import com.codeguard.dto.ReviewFindingResponse;
import com.codeguard.entity.PullRequest;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.repository.PullRequestRepository;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.repository.ReviewFindingRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Read-side service serving pull request summaries and findings to the dashboard.
 */
@Service
@RequiredArgsConstructor
public class PullRequestService {

    private final PullRequestRepository pullRequestRepository;
    private final ReviewFindingRepository reviewFindingRepository;
    private final RepositoryRepository repositoryRepository;

    @Transactional(readOnly = true)
    public List<PullRequestResponse> listPullRequests(UUID repoId) {
        List<PullRequest> pullRequests;
        if (repoId != null) {
            if (!repositoryRepository.existsById(repoId)) {
                throw new ResourceNotFoundException("Repository not found: " + repoId);
            }
            pullRequests = pullRequestRepository.findByRepositoryIdWithRepositoryOrderByUpdatedAtDesc(repoId);
        } else {
            pullRequests = pullRequestRepository.findAllWithRepositoryOrderByUpdatedAtDesc();
        }

        if (pullRequests.isEmpty()) {
            return List.of();
        }

        List<UUID> prIds = pullRequests.stream().map(PullRequest::getId).toList();
        Map<UUID, Long> countsByPrId = new HashMap<>();
        for (Object[] row : reviewFindingRepository.countGroupedByPullRequestIds(prIds)) {
            countsByPrId.put((UUID) row[0], (Long) row[1]);
        }

        return pullRequests.stream()
                .map(pr -> PullRequestResponse.from(pr, countsByPrId.getOrDefault(pr.getId(), 0L)))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<ReviewFindingResponse> listFindingsForPullRequest(UUID prId) {
        if (!pullRequestRepository.existsById(prId)) {
            throw new ResourceNotFoundException("Pull request not found: " + prId);
        }
        return reviewFindingRepository.findByPullRequestId(prId).stream()
                .map(ReviewFindingResponse::from)
                .toList();
    }
}
