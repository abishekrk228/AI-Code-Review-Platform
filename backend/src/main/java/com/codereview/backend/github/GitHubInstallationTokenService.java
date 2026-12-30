package com.codereview.backend.github;

import com.codereview.backend.config.GitHubClientConfig;
import com.codereview.backend.github.dto.GitHubInstallationTokenResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Service
public class GitHubInstallationTokenService {

    private static final String ACCESS_TOKENS_PATH = "/app/installations/{installation_id}/access_tokens";
    private static final Duration REFRESH_BUFFER = Duration.ofMinutes(5);

    private final GitHubAppJwtService appJwtService;
    private final RestClient gitHubRestClient;
    private final Clock clock;

    private final ConcurrentMap<Long, CachedToken> tokenCache = new ConcurrentHashMap<>();
    private final ConcurrentMap<Long, Object> installationLocks = new ConcurrentHashMap<>();

    @Autowired
    public GitHubInstallationTokenService(
        GitHubAppJwtService appJwtService,
        @Qualifier(GitHubClientConfig.GITHUB_REST_CLIENT_BEAN) RestClient gitHubRestClient
    ) {
        this(appJwtService, gitHubRestClient, Clock.systemUTC());
    }

    GitHubInstallationTokenService(
        GitHubAppJwtService appJwtService,
        RestClient gitHubRestClient,
        Clock clock
    ) {
        this.appJwtService = appJwtService;
        this.gitHubRestClient = gitHubRestClient;
        this.clock = clock;
    }

    public String getInstallationAccessToken(long installationId) {
        if (installationId <= 0) {
            throw new IllegalArgumentException("GitHub installation ID must be positive.");
        }

        Instant now = Instant.now(clock);
        CachedToken cached = tokenCache.get(installationId);
        if (isUsable(cached, now)) {
            return cached.token();
        }

        Object lock = installationLocks.computeIfAbsent(installationId, ignored -> new Object());
        synchronized (lock) {
            now = Instant.now(clock);
            cached = tokenCache.get(installationId);
            if (isUsable(cached, now)) {
                return cached.token();
            }

            CachedToken fresh = fetchInstallationToken(installationId);
            tokenCache.put(installationId, fresh);
            return fresh.token();
        }
    }

    private CachedToken fetchInstallationToken(long installationId) {
        String appJwt = appJwtService.generateAppJwt();
        if (appJwt == null || appJwt.isBlank()) {
            throw new IllegalStateException("Failed to generate GitHub App JWT.");
        }

        GitHubInstallationTokenResponse response;
        try {
            response = gitHubRestClient.post()
                .uri(ACCESS_TOKENS_PATH, installationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + appJwt)
                .retrieve()
                .body(GitHubInstallationTokenResponse.class);
        } catch (RestClientResponseException ex) {
            throw new IllegalStateException(
                "GitHub API rejected installation token request with status "
                    + ex.getStatusCode().value()
                    + "."
            );
        } catch (ResourceAccessException ex) {
            throw new IllegalStateException(
                "Unable to reach GitHub API while requesting installation access token.",
                ex
            );
        } catch (RestClientException ex) {
            throw new IllegalStateException(
                "Failed to retrieve installation access token from GitHub API.",
                ex
            );
        }

        return validateResponse(response);
    }

    private CachedToken validateResponse(GitHubInstallationTokenResponse response) {
        if (response == null) {
            throw new IllegalStateException("GitHub API returned an empty installation token response.");
        }
        if (response.token() == null || response.token().isBlank()) {
            throw new IllegalStateException("GitHub API returned a missing or blank installation token.");
        }
        if (response.expiresAt() == null || response.expiresAt().isBlank()) {
            throw new IllegalStateException("GitHub API returned a missing installation token expiration.");
        }

        Instant expiresAt;
        try {
            expiresAt = OffsetDateTime.parse(response.expiresAt().trim()).toInstant();
        } catch (DateTimeParseException ex) {
            throw new IllegalStateException("GitHub API returned an invalid installation token expiration.");
        }

        if (!expiresAt.isAfter(Instant.now(clock))) {
            throw new IllegalStateException("GitHub API returned an already expired installation token.");
        }

        return new CachedToken(response.token(), expiresAt);
    }

    private boolean isUsable(CachedToken cached, Instant now) {
        return cached != null && now.plus(REFRESH_BUFFER).isBefore(cached.expiresAt());
    }

    private record CachedToken(String token, Instant expiresAt) {
        @Override
        public String toString() {
            return "CachedToken[token=[REDACTED], expiresAt=" + expiresAt + "]";
        }
    }
}
