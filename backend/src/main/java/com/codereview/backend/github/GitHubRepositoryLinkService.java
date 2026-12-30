package com.codereview.backend.github;

import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.Project;
import com.codereview.backend.entity.ProjectGitHubRepository;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import com.codereview.backend.github.dto.GitHubRepoSummaryResponse;
import com.codereview.backend.github.dto.LinkRepositoryRequest;
import com.codereview.backend.github.dto.LinkedRepositoryResponse;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.ProjectGitHubRepositoryRepository;
import com.codereview.backend.repository.ProjectRepository;
import com.codereview.backend.repository.UserRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

@Service
public class GitHubRepositoryLinkService {

    private static final int REPO_PAGE_SIZE = 100;
    private static final int MAX_PAGES = 10;

    private final GitHubRepositoryService gitHubRepositoryService;
    private final ProjectRepository projectRepository;
    private final GitHubInstallationRepository installationRepository;
    private final ProjectGitHubRepositoryRepository linkRepository;
    private final UserRepository userRepository;

    public GitHubRepositoryLinkService(
        GitHubRepositoryService gitHubRepositoryService,
        ProjectRepository projectRepository,
        GitHubInstallationRepository installationRepository,
        ProjectGitHubRepositoryRepository linkRepository,
        UserRepository userRepository
    ) {
        this.gitHubRepositoryService = gitHubRepositoryService;
        this.projectRepository = projectRepository;
        this.installationRepository = installationRepository;
        this.linkRepository = linkRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public LinkedRepositoryResponse linkRepository(Long projectId, LinkRepositoryRequest request) {
        if (request == null || request.installationId() == null || request.installationId() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid installation ID is required.");
        }
        if (request.githubRepoId() == null || request.githubRepoId() <= 0) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A valid GitHub repository ID is required.");
        }

        User currentUser = getAuthenticatedUser();
        Long userId = currentUser.getId();

        // 1. Validate project ownership BEFORE touching GitHub or requesting any token.
        Project project = findOwnedProject(projectId, userId);

        // 2. Validate installation ownership BEFORE touching GitHub or requesting any token.
        GitHubInstallation installation = installationRepository
            .findByInstallationIdAndUserId(request.installationId(), userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "GitHub installation not found."
            ));

        // 3. Prevent linking a GitHub repository that is already linked to a different project.
        if (linkRepository.existsByGithubRepoIdAndProjectIdNot(request.githubRepoId(), projectId)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This GitHub repository is already linked to another project."
            );
        }

        // 4. Verify repository membership and fetch trusted metadata from GitHub.
        GitHubRepoSummaryResponse repo = findRepositoryInInstallation(
            installation.getInstallationId(),
            request.githubRepoId()
        );

        ProjectGitHubRepository link = linkRepository
            .findByProjectIdAndProjectUserId(projectId, userId)
            .orElseGet(() -> {
                ProjectGitHubRepository created = new ProjectGitHubRepository();
                created.setProject(project);
                return created;
            });

        link.setInstallation(installation);
        link.setGithubRepoId(repo.githubRepoId());
        link.setRepoName(repo.name());
        link.setRepoFullName(repo.fullName());
        link.setDescription(repo.description());
        link.setDefaultBranch(repo.defaultBranch());
        link.setPrivate(repo.isPrivate());
        link.setHtmlUrl(repo.htmlUrl());
        link.setLanguage(repo.language());

        try {
            ProjectGitHubRepository saved = linkRepository.save(link);
            return toResponse(saved);
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This repository or project link already exists."
            );
        }
    }

    @Transactional(readOnly = true)
    public LinkedRepositoryResponse getLinkedRepository(Long projectId) {
        User currentUser = getAuthenticatedUser();
        Long userId = currentUser.getId();

        findOwnedProject(projectId, userId);

        ProjectGitHubRepository link = linkRepository
            .findByProjectIdAndProjectUserId(projectId, userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "No GitHub repository is linked to this project."
            ));

        return toResponse(link);
    }

    @Transactional
    public void unlinkRepository(Long projectId) {
        User currentUser = getAuthenticatedUser();
        Long userId = currentUser.getId();

        findOwnedProject(projectId, userId);

        ProjectGitHubRepository link = linkRepository
            .findByProjectIdAndProjectUserId(projectId, userId)
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "No GitHub repository is linked to this project."
            ));

        // Deletes only the project-to-repository link; never deletes the GitHubInstallation.
        linkRepository.delete(link);
    }

    private GitHubRepoSummaryResponse findRepositoryInInstallation(
        Long installationId,
        Long targetGithubRepoId
    ) {
        for (int page = 1; page <= MAX_PAGES; page++) {
            GitHubRepoPageResponse pageResponse =
                gitHubRepositoryService.listRepositories(installationId, page, REPO_PAGE_SIZE);

            if (pageResponse == null || pageResponse.repositories() == null
                || pageResponse.repositories().isEmpty()) {
                break;
            }

            Optional<GitHubRepoSummaryResponse> match = pageResponse.repositories().stream()
                .filter(repo -> targetGithubRepoId.equals(repo.githubRepoId()))
                .findFirst();

            if (match.isPresent()) {
                return match.get();
            }

            if (page * REPO_PAGE_SIZE >= pageResponse.totalCount()) {
                break;
            }
        }

        throw new ResponseStatusException(
            HttpStatus.BAD_REQUEST,
            "The selected repository does not belong to this GitHub installation."
        );
    }

    private Project findOwnedProject(Long projectId, Long userId) {
        if (projectId == null || projectId <= 0) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found.");
        }
        return projectRepository.findByIdAndUserId(projectId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found."));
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

    private LinkedRepositoryResponse toResponse(ProjectGitHubRepository link) {
        return new LinkedRepositoryResponse(
            link.getId(),
            link.getProject().getId(),
            link.getInstallation().getInstallationId(),
            link.getGithubRepoId(),
            link.getRepoName(),
            link.getRepoFullName(),
            link.getDescription(),
            link.getDefaultBranch(),
            link.isPrivate(),
            link.getHtmlUrl(),
            link.getLanguage(),
            link.getLinkedAt(),
            link.getUpdatedAt()
        );
    }
}
