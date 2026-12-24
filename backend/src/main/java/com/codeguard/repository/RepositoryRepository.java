package com.codeguard.repository;

import com.codeguard.entity.Repository;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link Repository} persistence.
 */
public interface RepositoryRepository extends JpaRepository<Repository, UUID> {

    @EntityGraph(attributePaths = "user")
    Optional<Repository> findByGithubRepoId(Long githubRepoId);

    Optional<Repository> findByFullName(String fullName);

    List<Repository> findAllByOrderByCreatedAtDesc();

    List<Repository> findByUserId(UUID userId);

    List<Repository> findByUserIdAndIsActiveTrue(UUID userId);
}
