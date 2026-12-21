package com.codeguard.repository;

import com.codeguard.entity.FindingCategory;
import com.codeguard.entity.ReviewFinding;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link ReviewFinding} persistence.
 */
public interface ReviewFindingRepository extends JpaRepository<ReviewFinding, UUID> {

    List<ReviewFinding> findByPullRequestId(UUID prId);

    List<ReviewFinding> findByPullRequestIdAndIsResolvedFalse(UUID prId);

    List<ReviewFinding> findByPullRequestIdAndCategory(UUID prId, FindingCategory category);

    @Query("SELECT rf.pullRequest.id, COUNT(rf) FROM ReviewFinding rf WHERE rf.pullRequest.id IN :prIds GROUP BY rf.pullRequest.id")
    List<Object[]> countGroupedByPullRequestIds(@Param("prIds") Collection<UUID> prIds);

    @Modifying(flushAutomatically = true)
    @Query("DELETE FROM ReviewFinding rf WHERE rf.pullRequest.id = :prId")
    void deleteByPullRequestId(@Param("prId") UUID prId);
}
