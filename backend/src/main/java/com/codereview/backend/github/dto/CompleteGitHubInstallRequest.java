package com.codereview.backend.github.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record CompleteGitHubInstallRequest(
    @NotNull(message = "Installation ID is required")
    @Positive(message = "Installation ID must be positive")
    Long installationId,

    @NotBlank(message = "State token is required")
    String state
) {}
