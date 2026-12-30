package com.codereview.backend.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubRepositoryItem(
    Long id,
    String name,
    @JsonProperty("full_name") String fullName,
    String description,
    String language,
    @JsonProperty("default_branch") String defaultBranch,
    @JsonProperty("private") boolean isPrivate,
    @JsonProperty("html_url") String htmlUrl,
    GitHubRepoOwner owner
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GitHubRepoOwner(String login) {}
}
