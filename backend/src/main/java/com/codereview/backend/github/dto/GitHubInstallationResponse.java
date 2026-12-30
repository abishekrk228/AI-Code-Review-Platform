package com.codereview.backend.github.dto;

import java.time.Instant;

public record GitHubInstallationResponse(
    Long id,
    Long installationId,
    String accountLogin,
    String accountType,
    String repositorySelection,
    Instant createdAt,
    Instant updatedAt
) {}
