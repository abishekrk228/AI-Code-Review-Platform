package com.codereview.backend.github.dto;

public record GitHubRepoSummaryResponse(
    Long githubRepoId,
    String name,
    String fullName,
    String description,
    String language,
    String defaultBranch,
    boolean isPrivate,
    String htmlUrl,
    String ownerLogin
) {}
