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
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GitHubRepositoryLinkServiceTest {

    private static final Long USER_ID = 10L;
    private static final String USER_EMAIL = "owner@example.com";
    private static final Long PROJECT_ID = 101L;
    private static final Long INSTALLATION_ID = 50001L;
    private static final Long GITHUB_REPO_ID = 9001L;

    private GitHubRepositoryService gitHubRepositoryService;
    private ProjectRepository projectRepository;
    private GitHubInstallationRepository installationRepository;
    private ProjectGitHubRepositoryRepository linkRepository;
    private UserRepository userRepository;
    private GitHubRepositoryLinkService service;

    private User currentUser;
    private Project ownedProject;
    private GitHubInstallation ownedInstallation;

    @BeforeEach
    void setUp() {
        gitHubRepositoryService = mock(GitHubRepositoryService.class);
        projectRepository = mock(ProjectRepository.class);
        installationRepository = mock(GitHubInstallationRepository.class);
        linkRepository = mock(ProjectGitHubRepositoryRepository.class);
        userRepository = mock(UserRepository.class);

        service = new GitHubRepositoryLinkService(
            gitHubRepositoryService,
            projectRepository,
            installationRepository,
            linkRepository,
            userRepository
        );

        currentUser = new User();
        currentUser.setId(USER_ID);
        currentUser.setUsername("owner");
        currentUser.setEmail(USER_EMAIL);

        ownedProject = new Project();
        ownedProject.setId(PROJECT_ID);
        ownedProject.setName("My Review Project");
        ownedProject.setUser(currentUser);

        ownedInstallation = new GitHubInstallation();
        ownedInstallation.setId(7L);
        ownedInstallation.setInstallationId(INSTALLATION_ID);
        ownedInstallation.setUser(currentUser);

        SecurityContextHolder.getContext().setAuthentication(
            new UsernamePasswordAuthenticationToken(USER_EMAIL, null, List.of())
        );
        when(userRepository.findByEmail(USER_EMAIL)).thenReturn(Optional.of(currentUser));
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void linksVerifiedGitHubRepositoryToOwnedProject() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));
        when(linkRepository.existsByGithubRepoIdAndProjectIdNot(GITHUB_REPO_ID, PROJECT_ID))
            .thenReturn(false);
        when(linkRepository.findByProjectIdAndProjectUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.empty());

        GitHubRepoSummaryResponse repo = new GitHubRepoSummaryResponse(
            GITHUB_REPO_ID,
            "code-review-api",
            "abishek-dev/code-review-api",
            "Backend API",
            "Java",
            "main",
            true,
            "https://github.com/abishek-dev/code-review-api",
            "abishek-dev"
        );
        when(gitHubRepositoryService.listRepositories(INSTALLATION_ID, 1, 100))
            .thenReturn(new GitHubRepoPageResponse(1, 1, 100, List.of(repo)));

        when(linkRepository.save(any(ProjectGitHubRepository.class))).thenAnswer(inv -> {
            ProjectGitHubRepository saved = inv.getArgument(0);
            saved.setId(33L);
            saved.setLinkedAt(Instant.parse("2026-12-31T00:00:00Z"));
            saved.setUpdatedAt(Instant.parse("2026-12-31T00:00:00Z"));
            return saved;
        });

        LinkedRepositoryResponse response = service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        );

        assertThat(response.id()).isEqualTo(33L);
        assertThat(response.projectId()).isEqualTo(PROJECT_ID);
        assertThat(response.installationId()).isEqualTo(INSTALLATION_ID);
        assertThat(response.githubRepoId()).isEqualTo(GITHUB_REPO_ID);
        assertThat(response.repoName()).isEqualTo("code-review-api");
        assertThat(response.repoFullName()).isEqualTo("abishek-dev/code-review-api");
        assertThat(response.description()).isEqualTo("Backend API");
        assertThat(response.defaultBranch()).isEqualTo("main");
        assertThat(response.isPrivate()).isTrue();
        assertThat(response.language()).isEqualTo("Java");
        assertThat(response.htmlUrl()).isEqualTo("https://github.com/abishek-dev/code-review-api");
    }

    @Test
    void rejectsProjectNotOwnedOrMissingBeforeCallingGitHub() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.NOT_FOUND.value());

        verify(installationRepository, never()).findByInstallationIdAndUserId(anyLong(), anyLong());
        verify(gitHubRepositoryService, never()).listRepositories(anyLong(), anyInt(), anyInt());
    }

    @Test
    void rejectsInstallationNotOwnedOrMissingBeforeCallingGitHub() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.NOT_FOUND.value());

        verify(gitHubRepositoryService, never()).listRepositories(anyLong(), anyInt(), anyInt());
    }

    @Test
    void rejectsRepositoryAlreadyLinkedToAnotherProjectBeforeCallingGitHub() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));
        when(linkRepository.existsByGithubRepoIdAndProjectIdNot(GITHUB_REPO_ID, PROJECT_ID))
            .thenReturn(true);

        assertThatThrownBy(() -> service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.CONFLICT.value());

        verify(gitHubRepositoryService, never()).listRepositories(anyLong(), anyInt(), anyInt());
        verify(linkRepository, never()).save(any());
    }

    @Test
    void rejectsRepositoryNotBelongingToInstallation() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));
        when(linkRepository.existsByGithubRepoIdAndProjectIdNot(GITHUB_REPO_ID, PROJECT_ID))
            .thenReturn(false);

        GitHubRepoSummaryResponse otherRepo = new GitHubRepoSummaryResponse(
            9999L,
            "other-repo",
            "abishek-dev/other-repo",
            null,
            "Python",
            "main",
            false,
            "https://github.com/abishek-dev/other-repo",
            "abishek-dev"
        );
        when(gitHubRepositoryService.listRepositories(INSTALLATION_ID, 1, 100))
            .thenReturn(new GitHubRepoPageResponse(1, 1, 100, List.of(otherRepo)));

        assertThatThrownBy(() -> service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_REQUEST.value());

        verify(linkRepository, never()).save(any());
    }

    @Test
    void propagatesGitHubApiErrorsSafely() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));
        when(linkRepository.existsByGithubRepoIdAndProjectIdNot(GITHUB_REPO_ID, PROJECT_ID))
            .thenReturn(false);
        when(gitHubRepositoryService.listRepositories(INSTALLATION_ID, 1, 100))
            .thenThrow(new ResponseStatusException(
                HttpStatus.BAD_GATEWAY,
                "GitHub API rejected repository listing request with status 500."
            ));

        assertThatThrownBy(() -> service.linkRepository(
            PROJECT_ID,
            new LinkRepositoryRequest(INSTALLATION_ID, GITHUB_REPO_ID)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_GATEWAY.value());

        verify(linkRepository, never()).save(any());
    }

    @Test
    void retrievesLinkedRepositoryAndHandlesMissingLink() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));

        ProjectGitHubRepository link = new ProjectGitHubRepository();
        link.setId(33L);
        link.setProject(ownedProject);
        link.setInstallation(ownedInstallation);
        link.setGithubRepoId(GITHUB_REPO_ID);
        link.setRepoName("code-review-api");
        link.setRepoFullName("abishek-dev/code-review-api");
        link.setDescription("Backend API");
        link.setDefaultBranch("main");
        link.setPrivate(true);
        link.setHtmlUrl("https://github.com/abishek-dev/code-review-api");
        link.setLanguage("Java");

        when(linkRepository.findByProjectIdAndProjectUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(link));

        LinkedRepositoryResponse response = service.getLinkedRepository(PROJECT_ID);
        assertThat(response.repoFullName()).isEqualTo("abishek-dev/code-review-api");

        when(linkRepository.findByProjectIdAndProjectUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getLinkedRepository(PROJECT_ID))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.NOT_FOUND.value());
    }

    @Test
    void unlinksRepositoryWithoutDeletingInstallation() {
        when(projectRepository.findByIdAndUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(ownedProject));

        ProjectGitHubRepository link = new ProjectGitHubRepository();
        link.setId(33L);
        link.setProject(ownedProject);
        link.setInstallation(ownedInstallation);

        when(linkRepository.findByProjectIdAndProjectUserId(PROJECT_ID, USER_ID))
            .thenReturn(Optional.of(link));

        service.unlinkRepository(PROJECT_ID);

        verify(linkRepository).delete(link);
        verify(installationRepository, never()).delete(any());
    }
}
