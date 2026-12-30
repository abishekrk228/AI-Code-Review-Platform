package com.codereview.backend.github;

import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import com.codereview.backend.github.dto.GitHubRepoSummaryResponse;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubRepositoryServiceTest {

    private static final String BASE_URL = "https://api.github.com";
    private static final Long USER_ID = 10L;
    private static final String USER_EMAIL = "owner@example.com";
    private static final Long INSTALLATION_ID = 777888L;
    private static final String FAKE_INSTALL_TOKEN = "fake-installation-token";

    private GitHubInstallationTokenService tokenService;
    private MockRestServiceServer mockServer;
    private GitHubInstallationRepository installationRepository;
    private UserRepository userRepository;
    private GitHubRepositoryService service;
    private User currentUser;
    private GitHubInstallation ownedInstallation;

    @BeforeEach
    void setUp() {
        tokenService = mock(GitHubInstallationTokenService.class);
        installationRepository = mock(GitHubInstallationRepository.class);
        userRepository = mock(UserRepository.class);

        when(tokenService.getInstallationAccessToken(INSTALLATION_ID)).thenReturn(FAKE_INSTALL_TOKEN);

        RestClient.Builder builder = RestClient.builder()
            .baseUrl(BASE_URL)
            .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        mockServer = MockRestServiceServer.bindTo(builder).build();

        service = new GitHubRepositoryService(
            tokenService,
            builder.build(),
            installationRepository,
            userRepository
        );

        currentUser = new User();
        currentUser.setId(USER_ID);
        currentUser.setUsername("owner");
        currentUser.setEmail(USER_EMAIL);

        ownedInstallation = new GitHubInstallation();
        ownedInstallation.setId(1L);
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
    void listsRepositoriesWithExpectedEndpointHeadersAndMapping() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));

        String responseJson = """
            {
              "total_count": 2,
              "repositories": [
                {
                  "id": 1001,
                  "name": "code-review-api",
                  "full_name": "abishek-dev/code-review-api",
                  "description": "Spring Boot backend",
                  "language": "Java",
                  "default_branch": "main",
                  "private": true,
                  "html_url": "https://github.com/abishek-dev/code-review-api",
                  "owner": { "login": "abishek-dev", "extra_field": "ignored" },
                  "unknown_top_level": 42
                },
                {
                  "id": 1002,
                  "name": "review-ui",
                  "full_name": "abishek-dev/review-ui",
                  "description": null,
                  "language": "TypeScript",
                  "default_branch": "develop",
                  "private": false,
                  "html_url": "https://github.com/abishek-dev/review-ui",
                  "owner": { "login": "abishek-dev" }
                }
              ],
              "ignored_meta": true
            }
            """;

        mockServer.expect(
                ExpectedCount.once(),
                requestTo(BASE_URL + "/installation/repositories?per_page=25&page=2")
            )
            .andExpect(method(HttpMethod.GET))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + FAKE_INSTALL_TOKEN))
            .andExpect(header(HttpHeaders.ACCEPT, "application/vnd.github+json"))
            .andExpect(header("X-GitHub-Api-Version", "2022-11-28"))
            .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        GitHubRepoPageResponse result = service.listRepositories(INSTALLATION_ID, 2, 25);

        assertThat(result.totalCount()).isEqualTo(2);
        assertThat(result.page()).isEqualTo(2);
        assertThat(result.perPage()).isEqualTo(25);
        assertThat(result.repositories()).hasSize(2);

        GitHubRepoSummaryResponse first = result.repositories().get(0);
        assertThat(first.githubRepoId()).isEqualTo(1001L);
        assertThat(first.name()).isEqualTo("code-review-api");
        assertThat(first.fullName()).isEqualTo("abishek-dev/code-review-api");
        assertThat(first.description()).isEqualTo("Spring Boot backend");
        assertThat(first.language()).isEqualTo("Java");
        assertThat(first.defaultBranch()).isEqualTo("main");
        assertThat(first.isPrivate()).isTrue();
        assertThat(first.htmlUrl()).isEqualTo("https://github.com/abishek-dev/code-review-api");
        assertThat(first.ownerLogin()).isEqualTo("abishek-dev");

        mockServer.verify();
    }

    @Test
    void handlesEmptyRepositoryResponse() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));

        String emptyJson = """
            {"total_count": 0, "repositories": []}
            """;

        mockServer.expect(
                ExpectedCount.once(),
                requestTo(BASE_URL + "/installation/repositories?per_page=30&page=1")
            )
            .andRespond(withSuccess(emptyJson, MediaType.APPLICATION_JSON));

        GitHubRepoPageResponse result = service.listRepositories(INSTALLATION_ID, 1, 30);

        assertThat(result.totalCount()).isZero();
        assertThat(result.repositories()).isEmpty();
        mockServer.verify();
    }

    @Test
    void rejectsInvalidPaginationWithoutCallingTokenServiceOrGitHub() {
        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 0, 30))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_REQUEST.value());

        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 1, 0))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_REQUEST.value());

        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 1, 101))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_REQUEST.value());

        verify(tokenService, never()).getInstallationAccessToken(anyLong());
        mockServer.verify();
    }

    @Test
    void rejectsMissingOrUnownedInstallationBeforeRequestingToken() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 1, 30))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.NOT_FOUND.value());

        verify(tokenService, never()).getInstallationAccessToken(anyLong());
        mockServer.verify();
    }

    @Test
    void handlesGitHubHttpErrorsWithoutExposingBodyOrToken() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));

        mockServer.expect(
                ExpectedCount.once(),
                requestTo(BASE_URL + "/installation/repositories?per_page=30&page=1")
            )
            .andRespond(withStatus(HttpStatus.FORBIDDEN)
                .contentType(MediaType.APPLICATION_JSON)
                .body("{\"message\":\"raw-secret-error\"}"));

        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 1, 30))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(ex -> {
                ResponseStatusException rse = (ResponseStatusException) ex;
                assertThat(rse.getStatusCode().value()).isEqualTo(HttpStatus.BAD_GATEWAY.value());
                assertThat(rse.getReason())
                    .contains("403")
                    .doesNotContain("raw-secret-error")
                    .doesNotContain(FAKE_INSTALL_TOKEN);
            });

        mockServer.verify();
    }

    @Test
    void handlesNetworkFailuresSafely() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(ownedInstallation));

        mockServer.expect(
                ExpectedCount.once(),
                requestTo(BASE_URL + "/installation/repositories?per_page=30&page=1")
            )
            .andRespond(withException(new IOException("Read timed out")));

        assertThatThrownBy(() -> service.listRepositories(INSTALLATION_ID, 1, 30))
            .isInstanceOf(ResponseStatusException.class)
            .satisfies(ex -> {
                ResponseStatusException rse = (ResponseStatusException) ex;
                assertThat(rse.getStatusCode().value()).isEqualTo(HttpStatus.BAD_GATEWAY.value());
                assertThat(rse.getReason())
                    .contains("Unable to reach GitHub API")
                    .doesNotContain(FAKE_INSTALL_TOKEN);
            });

        mockServer.verify();
    }
}
