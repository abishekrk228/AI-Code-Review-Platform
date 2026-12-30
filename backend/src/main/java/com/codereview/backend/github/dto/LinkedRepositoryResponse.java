package com.codereview.backend.github.dto;

import java.time.Instant;

public record LinkedRepositoryResponse(
    Long id,
    Long projectId,
    Long installationId,
    Long githubRepoId,
    String repoName,
    String repoFullName,
    String description,
    String defaultBranch,
    boolean isPrivate,
    String htmlUrl,
    String language,
    Instant linkedAt,
    Instant updatedAt
) {}
