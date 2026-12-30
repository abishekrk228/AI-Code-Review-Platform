package com.codereview.backend.github.dto;

import java.util.List;

public record GitHubRepoPageResponse(
    int totalCount,
    int page,
    int perPage,
    List<GitHubRepoSummaryResponse> repositories
) {}
