package com.codereview.backend.dto;

import java.time.LocalDateTime;

public record ProjectResponse(
    Long id,
    String name,
    String description,
    String language,
    String framework,
    String projectType,
    LocalDateTime createdAt,
    LocalDateTime updatedAt
) {}
