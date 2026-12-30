package com.codereview.backend.github;

import com.codereview.backend.config.GitHubClientConfig;
import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import com.codereview.backend.github.dto.GitHubRepoSummaryResponse;
import com.codereview.backend.github.dto.GitHubRepositoryItem;
import com.codereview.backend.github.dto.GitHubRepositoryListResponse;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class GitHubRepositoryService {

    private static final String INSTALLATION_REPOS_PATH = "/installation/repositories";
    private static final int MIN_PER_PAGE = 1;
    private static final int MAX_PER_PAGE = 100;

    private final GitHubInstallationTokenService tokenService;
    private final RestClient gitHubRestClient;
    private final GitHubInstallationRepository installationRepository;
    private final UserRepository userRepository;

    public GitHubRepositoryService(
        GitHubInstallationTokenService tokenService,
        @Qualifier(GitHubClientConfig.GITHUB_REST_CLIENT_BEAN) RestClient gitHubRestClient,
        GitHubInstallationRepository installationRepository,
        UserRepository userRepository
    ) {
        this.tokenService = tokenService;
        this.gitHubRestClient = gitHubRestClient;
        this.installationRepository = installationRepository;
        this.userRepository = userRepository;
    }

    @Transactional(readOnly = true)
    public GitHubRepoPageResponse listRepositories(Long installationId, int page, int perPage) {
        validatePagination(page, perPage);

        User currentUser = getAuthenticatedUser();
        if (installationId == null || installationId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "GitHub installation not found.");
        }

        // Verify ownership BEFORE requesting any installation access token.
        GitHubInstallation installation = installationRepository
            .findByInstallationIdAndUserId(installationId, currentUser.getId())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "GitHub installation not found."
            ));

        String installationToken = tokenService.getInstallationAccessToken(installation.getInstallationId());
        if (installationToken == null || installationToken.isBlank()) {
            throw new IllegalStateException("Failed to obtain GitHub installation access token.");
        }

        GitHubRepositoryListResponse response = fetchRepositories(installationToken, page, perPage);
        if (response == null || response.repositories() == null) {
            return new GitHubRepoPageResponse(0, page, perPage, List.of());
        }

        List<GitHubRepoSummaryResponse> summaries = response.repositories().stream()
            .map(this::toSummary)
            .toList();

        return new GitHubRepoPageResponse(response.totalCount(), page, perPage, summaries);
    }

    private GitHubRepositoryListResponse fetchRepositories(
        String installationToken,
        int page,
        int perPage
    ) {
        try {
            return gitHubRestClient.get()
                .uri(uriBuilder -> uriBuilder
                    .path(INSTALLATION_REPOS_PATH)
                    .queryParam("per_page", perPage)
                    .queryParam("page", page)
                    .build())
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + installationToken)
                .retrieve()
                .body(GitHubRepositoryListResponse.class);
        } catch (RestClientResponseException ex) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "GitHub API rejected repository listing request with status "
                    + ex.getStatusCode().value()
                    + "."
            );
        } catch (ResourceAccessException ex) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Unable to reach GitHub API while listing repositories."
            );
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Failed to list repositories from GitHub API."
            );
        }
    }

    private void validatePagination(int page, int perPage) {
        if (page < 1) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Page must be greater than or equal to 1."
            );
        }
        if (perPage < MIN_PER_PAGE || perPage > MAX_PER_PAGE) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "perPage must be between 1 and 100."
            );
        }
    }

    private User getAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken
            || authentication.getName() == null
            || authentication.getName().isBlank()) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }

        String normalizedEmail = authentication.getName().trim().toLowerCase();
        return userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new UsernameNotFoundException("Authenticated user not found."));
    }

    private GitHubRepoSummaryResponse toSummary(GitHubRepositoryItem item) {
        return new GitHubRepoSummaryResponse(
            item.id(),
            item.name(),
            item.fullName(),
            item.description(),
            item.language(),
            item.defaultBranch(),
            item.isPrivate(),
            item.htmlUrl(),
            item.owner() != null ? item.owner().login() : null
        );
    }
}
