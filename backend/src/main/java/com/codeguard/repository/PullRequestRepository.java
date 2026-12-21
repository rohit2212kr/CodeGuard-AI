package com.codeguard.repository;

import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link PullRequest} persistence.
 */
public interface PullRequestRepository extends JpaRepository<PullRequest, UUID> {

    Optional<PullRequest> findByRepositoryIdAndPrNumber(UUID repoId, Integer prNumber);

    List<PullRequest> findByRepositoryIdOrderByCreatedAtDesc(UUID repoId);

    List<PullRequest> findByStatus(PrStatus status);
}
