package com.codereview.backend.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ProjectRequest(
    @NotBlank(message = "Project name is required")
    @Size(max = 150, message = "Project name must not exceed 150 characters")
    String name,

    @Size(max = 5000, message = "Description must not exceed 5000 characters")
    String description,

    @Size(max = 50, message = "Language must not exceed 50 characters")
    String language,

    @Size(max = 100, message = "Framework must not exceed 100 characters")
    String framework,

    @Size(max = 50, message = "Project type must not exceed 50 characters")
    String projectType
) {}
