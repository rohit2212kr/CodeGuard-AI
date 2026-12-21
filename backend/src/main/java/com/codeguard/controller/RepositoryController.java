package com.codeguard.controller;

import com.codeguard.dto.CreateRepositoryRequest;
import com.codeguard.dto.RepositoryResponse;
import com.codeguard.service.RepositoryService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

/**
 * Dashboard REST endpoints for registering and managing tracked GitHub repositories.
 */
@RestController
@RequestMapping("/api/repositories")
@RequiredArgsConstructor
public class RepositoryController {

    private final RepositoryService repositoryService;

    @GetMapping
    public ResponseEntity<List<RepositoryResponse>> listRepositories() {
        return ResponseEntity.ok(repositoryService.listRepositories());
    }

    @PostMapping
    public ResponseEntity<RepositoryResponse> createRepository(@Valid @RequestBody CreateRepositoryRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(repositoryService.createRepository(request));
    }

    @PatchMapping("/{id}/toggle")
    public ResponseEntity<RepositoryResponse> toggleRepository(@PathVariable UUID id) {
        return ResponseEntity.ok(repositoryService.toggleRepository(id));
    }
}
