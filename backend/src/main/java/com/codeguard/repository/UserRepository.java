package com.codeguard.repository;

import com.codeguard.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link User} persistence.
 */
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByGithubId(Long githubId);

    Optional<User> findByUsername(String username);

    Optional<User> findFirstByOrderByCreatedAtAsc();

    Optional<User> findFirstByGithubAccessTokenIsNotNullOrderByTokenUpdatedAtDesc();

    boolean existsByGithubId(Long githubId);
}
