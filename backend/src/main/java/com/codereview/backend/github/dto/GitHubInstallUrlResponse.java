package com.codereview.backend.github.dto;

import java.time.Instant;

public record GitHubInstallUrlResponse(
    String installUrl,
    Instant expiresAt
) {}
