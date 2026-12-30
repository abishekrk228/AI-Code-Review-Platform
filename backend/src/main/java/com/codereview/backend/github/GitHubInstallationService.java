package com.codereview.backend.github;

import com.codereview.backend.config.GitHubAppProperties;
import com.codereview.backend.config.GitHubClientConfig;
import com.codereview.backend.entity.GitHubInstallState;
import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.dto.CompleteGitHubInstallRequest;
import com.codereview.backend.github.dto.GitHubInstallUrlResponse;
import com.codereview.backend.github.dto.GitHubInstallationApiResponse;
import com.codereview.backend.github.dto.GitHubInstallationResponse;
import com.codereview.backend.repository.GitHubInstallStateRepository;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.ProjectGitHubRepositoryRepository;
import com.codereview.backend.repository.UserRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.dao.DataIntegrityViolationException;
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

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;

@Service
public class GitHubInstallationService {

    private static final String INSTALL_URL_TEMPLATE = "https://github.com/apps/%s/installations/new?state=%s";
    private static final String INSTALLATION_API_PATH = "/app/installations/{installation_id}";
    private static final Duration STATE_TTL = Duration.ofMinutes(10);
    private static final int STATE_BYTES = 32;

    private final GitHubAppProperties properties;
    private final GitHubAppJwtService appJwtService;
    private final RestClient gitHubRestClient;
    private final GitHubInstallStateRepository installStateRepository;
    private final GitHubInstallationRepository installationRepository;
    private final ProjectGitHubRepositoryRepository projectRepositoryLinkRepository;
    private final UserRepository userRepository;
    private final Clock clock;
    private final SecureRandom secureRandom = new SecureRandom();

    @Autowired
    public GitHubInstallationService(
        GitHubAppProperties properties,
        GitHubAppJwtService appJwtService,
        @Qualifier(GitHubClientConfig.GITHUB_REST_CLIENT_BEAN) RestClient gitHubRestClient,
        GitHubInstallStateRepository installStateRepository,
        GitHubInstallationRepository installationRepository,
        ProjectGitHubRepositoryRepository projectRepositoryLinkRepository,
        UserRepository userRepository
    ) {
        this(
            properties,
            appJwtService,
            gitHubRestClient,
            installStateRepository,
            installationRepository,
            projectRepositoryLinkRepository,
            userRepository,
            Clock.systemUTC()
        );
    }

    GitHubInstallationService(
        GitHubAppProperties properties,
        GitHubAppJwtService appJwtService,
        RestClient gitHubRestClient,
        GitHubInstallStateRepository installStateRepository,
        GitHubInstallationRepository installationRepository,
        ProjectGitHubRepositoryRepository projectRepositoryLinkRepository,
        UserRepository userRepository,
        Clock clock
    ) {
        this.properties = properties;
        this.appJwtService = appJwtService;
        this.gitHubRestClient = gitHubRestClient;
        this.installStateRepository = installStateRepository;
        this.installationRepository = installationRepository;
        this.projectRepositoryLinkRepository = projectRepositoryLinkRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }

    @Transactional
    public GitHubInstallUrlResponse generateInstallUrl() {
        User currentUser = getAuthenticatedUser();
        String appName = requireAppName();

        Instant now = Instant.now(clock);
        Instant expiresAt = now.plus(STATE_TTL);

        installStateRepository.deleteByExpiresAtBefore(now);

        String rawState = generateRandomState();
        String stateHash = sha256Hex(rawState);

        GitHubInstallState stateEntity = new GitHubInstallState();
        stateEntity.setStateHash(stateHash);
        stateEntity.setUser(currentUser);
        stateEntity.setExpiresAt(expiresAt);
        stateEntity.setCreatedAt(now);
        installStateRepository.save(stateEntity);

        String encodedAppName = URLEncoder.encode(appName, StandardCharsets.UTF_8);
        String encodedState = URLEncoder.encode(rawState, StandardCharsets.UTF_8);
        String installUrl = INSTALL_URL_TEMPLATE.formatted(encodedAppName, encodedState);

        return new GitHubInstallUrlResponse(installUrl, expiresAt);
    }

    @Transactional
    public GitHubInstallationResponse completeInstallation(CompleteGitHubInstallRequest request) {
        User currentUser = getAuthenticatedUser();

        if (request == null || request.installationId() == null || request.installationId() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid installation ID is required.");
        }
        if (request.state() == null || request.state().isBlank()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Installation state is required.");
        }

        Instant now = Instant.now(clock);
        String stateHash = sha256Hex(request.state().trim());

        int consumed = installStateRepository.markStateUsedIfValid(stateHash, currentUser.getId(), now);
        if (consumed != 1) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST,
                "Invalid, expired, or already used GitHub installation state."
            );
        }

        Long installationId = request.installationId();
        Optional<GitHubInstallation> existingOpt = installationRepository.findByInstallationId(installationId);
        if (existingOpt.isPresent() && !existingOpt.get().getUser().getId().equals(currentUser.getId())) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This GitHub installation is already connected to another account."
            );
        }

        GitHubInstallationApiResponse apiResponse = fetchInstallationFromGitHub(installationId);
        if (apiResponse == null
            || apiResponse.account() == null
            || apiResponse.account().login() == null
            || apiResponse.account().login().isBlank()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "GitHub API returned incomplete installation metadata."
            );
        }

        GitHubInstallation installation = existingOpt.orElseGet(() -> {
            GitHubInstallation created = new GitHubInstallation();
            created.setInstallationId(installationId);
            created.setUser(currentUser);
            return created;
        });

        installation.setAccountLogin(apiResponse.account().login().trim());
        installation.setAccountType(trimToNull(apiResponse.account().type()));
        installation.setRepositorySelection(trimToNull(apiResponse.repositorySelection()));

        try {
            GitHubInstallation saved = installationRepository.save(installation);
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This GitHub installation is already connected to another account."
            );
        }
    }

    @Transactional(readOnly = true)
    public List<GitHubInstallationResponse> listInstallations() {
        User currentUser = getAuthenticatedUser();
        return installationRepository.findByUserId(currentUser.getId()).stream()
            .map(this::toResponse)
            .toList();
    }

    @Transactional
    public void disconnectInstallation(Long installationId) {
        User currentUser = getAuthenticatedUser();
        if (installationId == null || installationId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "GitHub installation not found.");
        }

        GitHubInstallation installation = installationRepository
            .findByInstallationIdAndUserId(installationId, currentUser.getId())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "GitHub installation not found."
            ));

        projectRepositoryLinkRepository.deleteByInstallationIdAndInstallationUserId(
            installation.getId(),
            currentUser.getId()
        );
        installationRepository.delete(installation);
    }

    private GitHubInstallationApiResponse fetchInstallationFromGitHub(Long installationId) {
        String appJwt = appJwtService.generateAppJwt();
        if (appJwt == null || appJwt.isBlank()) {
            throw new IllegalStateException("Failed to generate GitHub App JWT.");
        }

        try {
            return gitHubRestClient.get()
                .uri(INSTALLATION_API_PATH, installationId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + appJwt)
                .retrieve()
                .body(GitHubInstallationApiResponse.class);
        } catch (RestClientResponseException ex) {
            if (ex.getStatusCode().value() == HttpStatus.NOT_FOUND.value()) {
                throw new ResponseStatusException(
                    HttpStatus.NOT_FOUND,
                    "GitHub installation was not found."
                );
            }
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "GitHub API rejected installation lookup with status " + ex.getStatusCode().value() + "."
            );
        } catch (ResourceAccessException ex) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Unable to reach GitHub API while verifying installation."
            );
        } catch (RestClientException ex) {
            throw new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "Failed to verify installation with GitHub API."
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

    private String requireAppName() {
        if (properties.appName() == null || properties.appName().isBlank()) {
            throw new IllegalStateException(
                "GitHub App name is not configured. Set the GITHUB_APP_NAME environment variable."
            );
        }
        return properties.appName().trim();
    }

    private String generateRandomState() {
        byte[] bytes = new byte[STATE_BYTES];
        secureRandom.nextBytes(bytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    }

    static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hash = digest.digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 algorithm is unavailable.", ex);
        }
    }

    private GitHubInstallationResponse toResponse(GitHubInstallation installation) {
        return new GitHubInstallationResponse(
            installation.getId(),
            installation.getInstallationId(),
            installation.getAccountLogin(),
            installation.getAccountType(),
            installation.getRepositorySelection(),
            installation.getCreatedAt(),
            installation.getUpdatedAt()
        );
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
