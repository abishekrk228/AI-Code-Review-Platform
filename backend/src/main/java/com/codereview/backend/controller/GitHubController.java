package com.codereview.backend.controller;

import com.codereview.backend.github.GitHubInstallationService;
import com.codereview.backend.github.GitHubRepositoryService;
import com.codereview.backend.github.dto.CompleteGitHubInstallRequest;
import com.codereview.backend.github.dto.GitHubInstallUrlResponse;
import com.codereview.backend.github.dto.GitHubInstallationResponse;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/api/github")
public class GitHubController {

    private final GitHubInstallationService installationService;
    private final GitHubRepositoryService repositoryService;

    public GitHubController(
        GitHubInstallationService installationService,
        GitHubRepositoryService repositoryService
    ) {
        this.installationService = installationService;
        this.repositoryService = repositoryService;
    }

    @GetMapping("/install-url")
    public ResponseEntity<GitHubInstallUrlResponse> getInstallUrl() {
        return ResponseEntity.ok(installationService.generateInstallUrl());
    }

    @PostMapping("/installations/complete")
    public ResponseEntity<GitHubInstallationResponse> completeInstallation(
        @Valid @RequestBody CompleteGitHubInstallRequest request
    ) {
        GitHubInstallationResponse response = installationService.completeInstallation(request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping("/installations")
    public ResponseEntity<List<GitHubInstallationResponse>> listInstallations() {
        return ResponseEntity.ok(installationService.listInstallations());
    }

    @DeleteMapping("/installations/{installationId}")
    public ResponseEntity<Void> disconnectInstallation(@PathVariable Long installationId) {
        installationService.disconnectInstallation(installationId);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/installations/{installationId}/repositories")
    public ResponseEntity<GitHubRepoPageResponse> listRepositories(
        @PathVariable Long installationId,
        @RequestParam(defaultValue = "1") int page,
        @RequestParam(defaultValue = "30") int perPage
    ) {
        return ResponseEntity.ok(repositoryService.listRepositories(installationId, page, perPage));
    }
}
