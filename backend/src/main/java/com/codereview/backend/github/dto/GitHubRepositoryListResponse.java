package com.codereview.backend.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubRepositoryListResponse(
    @JsonProperty("total_count") int totalCount,
    List<GitHubRepositoryItem> repositories
) {}
