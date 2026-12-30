package com.codereview.backend.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubInstallationApiResponse(
    Long id,
    GitHubAccount account,
    @JsonProperty("repository_selection") String repositorySelection
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record GitHubAccount(
        String login,
        String type
    ) {}
}
