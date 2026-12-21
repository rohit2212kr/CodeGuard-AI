package com.codeguard.repository;

import com.codeguard.entity.PrStatus;
import com.codeguard.entity.PullRequest;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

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

    @Query("SELECT pr FROM PullRequest pr JOIN FETCH pr.repository ORDER BY pr.updatedAt DESC")
    List<PullRequest> findAllWithRepositoryOrderByUpdatedAtDesc();

    @Query("SELECT pr FROM PullRequest pr JOIN FETCH pr.repository WHERE pr.repository.id = :repoId ORDER BY pr.updatedAt DESC")
    List<PullRequest> findByRepositoryIdWithRepositoryOrderByUpdatedAtDesc(@Param("repoId") UUID repoId);
}
