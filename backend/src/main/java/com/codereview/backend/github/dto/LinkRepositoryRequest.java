package com.codereview.backend.github.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LinkRepositoryRequest(
    @NotNull(message = "GitHub installation ID is required")
    @Positive(message = "GitHub installation ID must be positive")
    Long installationId,

    @NotNull(message = "GitHub repository ID is required")
    @Positive(message = "GitHub repository ID must be positive")
    Long githubRepoId
) {}
