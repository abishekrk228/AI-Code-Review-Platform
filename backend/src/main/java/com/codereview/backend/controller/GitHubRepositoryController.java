package com.codereview.backend.controller;

import com.codereview.backend.github.GitHubRepositoryLinkService;
import com.codereview.backend.github.dto.LinkRepositoryRequest;
import com.codereview.backend.github.dto.LinkedRepositoryResponse;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/projects/{projectId}/github-repository")
public class GitHubRepositoryController {

    private final GitHubRepositoryLinkService linkService;

    public GitHubRepositoryController(GitHubRepositoryLinkService linkService) {
        this.linkService = linkService;
    }

    @PostMapping
    public ResponseEntity<LinkedRepositoryResponse> linkRepository(
        @PathVariable Long projectId,
        @Valid @RequestBody LinkRepositoryRequest request
    ) {
        LinkedRepositoryResponse response = linkService.linkRepository(projectId, request);
        return ResponseEntity.status(HttpStatus.CREATED).body(response);
    }

    @GetMapping
    public ResponseEntity<LinkedRepositoryResponse> getLinkedRepository(@PathVariable Long projectId) {
        return ResponseEntity.ok(linkService.getLinkedRepository(projectId));
    }

    @DeleteMapping
    public ResponseEntity<Void> unlinkRepository(@PathVariable Long projectId) {
        linkService.unlinkRepository(projectId);
        return ResponseEntity.noContent().build();
    }
}
