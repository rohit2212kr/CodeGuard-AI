package com.codeguard.repository;

import com.codeguard.entity.TeamRule;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

/**
 * Spring Data JPA repository for {@link TeamRule} persistence.
 */
public interface TeamRuleRepository extends JpaRepository<TeamRule, UUID> {

    List<TeamRule> findByRepositoryId(UUID repoId);

    List<TeamRule> findByRepositoryIdAndIsEnabledTrue(UUID repoId);
}
