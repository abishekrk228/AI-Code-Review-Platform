package com.codereview.backend.github.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record GitHubInstallationTokenResponse(
    String token,
    @JsonProperty("expires_at") String expiresAt,
    Map<String, String> permissions,
    @JsonProperty("repository_selection") String repositorySelection
) {
    @Override
    public String toString() {
        return "GitHubInstallationTokenResponse[token=[REDACTED], expiresAt="
            + expiresAt
            + ", repositorySelection="
            + repositorySelection
            + "]";
    }
}
