package com.codeguard.service;

import com.codeguard.dto.CreateRepositoryRequest;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.entity.Repository;
import com.codeguard.entity.User;
import com.codeguard.exception.DuplicateResourceException;
import com.codeguard.exception.ResourceNotFoundException;
import com.codeguard.repository.RepositoryRepository;
import com.codeguard.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

/**
 * Application service for registering and managing tracked GitHub repositories.
 */
@Service
@RequiredArgsConstructor
public class RepositoryService {

    private final RepositoryRepository repositoryRepository;
    private final UserRepository userRepository;

    @Transactional(readOnly = true)
    public List<RepositoryResponse> listRepositories() {
        return repositoryRepository.findAllByOrderByCreatedAtDesc().stream()
                .map(RepositoryResponse::from)
                .toList();
    }

    @Transactional
    public RepositoryResponse createRepository(CreateRepositoryRequest request) {
        if (repositoryRepository.findByGithubRepoId(request.githubRepoId()).isPresent()) {
            throw new DuplicateResourceException(
                    "Repository with githubRepoId " + request.githubRepoId() + " is already registered"
            );
        }

        User owner = resolveOwner(request.userId());
        Repository entity = Repository.builder()
                .user(owner)
                .githubRepoId(request.githubRepoId())
                .fullName(request.fullName().trim())
                .webhookSecret(request.webhookSecret())
                .isActive(request.isActive() != null ? request.isActive() : Boolean.TRUE)
                .build();

        return RepositoryResponse.from(repositoryRepository.save(entity));
    }

    @Transactional
    public RepositoryResponse toggleRepository(UUID id) {
        Repository repo = repositoryRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Repository not found: " + id));
        repo.setIsActive(!Boolean.TRUE.equals(repo.getIsActive()));
        return RepositoryResponse.from(repositoryRepository.save(repo));
    }

    private User resolveOwner(UUID userId) {
        if (userId != null) {
            return userRepository.findById(userId)
                    .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
        }
        return userRepository.findFirstByOrderByCreatedAtAsc()
                .orElseGet(() -> userRepository.save(User.builder()
                        .githubId(0L)
                        .username("codeguard-local")
                        .build()));
    }
}
