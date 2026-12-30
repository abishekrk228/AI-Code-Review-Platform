package com.codereview.backend.github;

import com.codereview.backend.config.GitHubAppProperties;
import com.codereview.backend.entity.GitHubInstallState;
import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.dto.CompleteGitHubInstallRequest;
import com.codereview.backend.github.dto.GitHubInstallUrlResponse;
import com.codereview.backend.github.dto.GitHubInstallationResponse;
import com.codereview.backend.repository.GitHubInstallStateRepository;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.ProjectGitHubRepositoryRepository;
import com.codereview.backend.repository.UserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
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

import java.net.URI;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubInstallationServiceTest {

    private static final String BASE_URL = "https://api.github.com";
    private static final String APP_NAME = "ai-code-review-test";
    private static final String FAKE_APP_JWT = "fake.app.jwt";
    private static final Instant FIXED_NOW = Instant.parse("2026-12-30T18:30:00Z");
    private static final Long USER_ID = 10L;
    private static final String USER_EMAIL = "owner@example.com";
    private static final Long OTHER_USER_ID = 20L;
    private static final Long INSTALLATION_ID = 555666L;

    private GitHubAppJwtService appJwtService;
    private MockRestServiceServer mockServer;
    private GitHubInstallStateRepository stateRepository;
    private GitHubInstallationRepository installationRepository;
    private ProjectGitHubRepositoryRepository linkRepository;
    private UserRepository userRepository;
    private GitHubInstallationService service;
    private User currentUser;

    @BeforeEach
    void setUp() {
        appJwtService = mock(GitHubAppJwtService.class);
        stateRepository = mock(GitHubInstallStateRepository.class);
        installationRepository = mock(GitHubInstallationRepository.class);
        linkRepository = mock(ProjectGitHubRepositoryRepository.class);
        userRepository = mock(UserRepository.class);

        when(appJwtService.generateAppJwt()).thenReturn(FAKE_APP_JWT);

        RestClient.Builder builder = RestClient.builder()
            .baseUrl(BASE_URL)
            .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28");
        mockServer = MockRestServiceServer.bindTo(builder).build();

        Clock fixedClock = Clock.fixed(FIXED_NOW, ZoneOffset.UTC);
        service = new GitHubInstallationService(
            new GitHubAppProperties("12345", APP_NAME, "/unused.pem"),
            appJwtService,
            builder.build(),
            stateRepository,
            installationRepository,
            linkRepository,
            userRepository,
            fixedClock
        );

        currentUser = new User();
        currentUser.setId(USER_ID);
        currentUser.setUsername("owner");
        currentUser.setEmail(USER_EMAIL);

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
    void generatesInstallUrlAndStoresOnlySha256Hash() {
        GitHubInstallUrlResponse response = service.generateInstallUrl();

        assertThat(response.installUrl())
            .startsWith("https://github.com/apps/" + APP_NAME + "/installations/new?state=");
        assertThat(response.expiresAt()).isEqualTo(FIXED_NOW.plus(Duration.ofMinutes(10)));

        String rawState = URI.create(response.installUrl()).getRawQuery().replace("state=", "");
        assertThat(rawState).hasSizeGreaterThanOrEqualTo(43).doesNotContain("=", "+", "/");

        ArgumentCaptor<GitHubInstallState> captor = ArgumentCaptor.forClass(GitHubInstallState.class);
        verify(stateRepository).deleteByExpiresAtBefore(FIXED_NOW);
        verify(stateRepository).save(captor.capture());

        GitHubInstallState saved = captor.getValue();
        assertThat(saved.getStateHash()).isEqualTo(GitHubInstallationService.sha256Hex(rawState));
        assertThat(saved.getStateHash()).isNotEqualTo(rawState);
        assertThat(saved.getUser().getId()).isEqualTo(USER_ID);
        assertThat(saved.getExpiresAt()).isEqualTo(FIXED_NOW.plus(Duration.ofMinutes(10)));
        assertThat(saved.getUsedAt()).isNull();
    }

    @Test
    void completesInstallationWithValidStateAndSavesMetadata() {
        String rawState = "valid-random-state";
        String expectedHash = GitHubInstallationService.sha256Hex(rawState);

        when(stateRepository.markStateUsedIfValid(expectedHash, USER_ID, FIXED_NOW)).thenReturn(1);
        when(installationRepository.findByInstallationId(INSTALLATION_ID)).thenReturn(Optional.empty());
        when(installationRepository.save(any(GitHubInstallation.class))).thenAnswer(inv -> {
            GitHubInstallation inst = inv.getArgument(0);
            inst.setId(99L);
            inst.setCreatedAt(FIXED_NOW);
            inst.setUpdatedAt(FIXED_NOW);
            return inst;
        });

        String apiJson = """
            {
              "id": %d,
              "account": { "login": "abishek-dev", "type": "User" },
              "repository_selection": "selected"
            }
            """.formatted(INSTALLATION_ID);

        mockServer.expect(ExpectedCount.once(), requestTo(BASE_URL + "/app/installations/" + INSTALLATION_ID))
            .andExpect(method(HttpMethod.GET))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + FAKE_APP_JWT))
            .andRespond(withSuccess(apiJson, MediaType.APPLICATION_JSON));

        GitHubInstallationResponse response = service.completeInstallation(
            new CompleteGitHubInstallRequest(INSTALLATION_ID, rawState)
        );

        assertThat(response.id()).isEqualTo(99L);
        assertThat(response.installationId()).isEqualTo(INSTALLATION_ID);
        assertThat(response.accountLogin()).isEqualTo("abishek-dev");
        assertThat(response.accountType()).isEqualTo("User");
        assertThat(response.repositorySelection()).isEqualTo("selected");
        mockServer.verify();
    }

    @Test
    void rejectsInvalidExpiredOrReusedStateWithoutCallingGitHub() {
        when(stateRepository.markStateUsedIfValid(any(), eq(USER_ID), eq(FIXED_NOW))).thenReturn(0);

        assertThatThrownBy(() -> service.completeInstallation(
            new CompleteGitHubInstallRequest(INSTALLATION_ID, "bad-or-expired-or-reused-state")
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.BAD_REQUEST.value());

        verify(appJwtService, never()).generateAppJwt();
        verify(installationRepository, never()).save(any());
        mockServer.verify();
    }

    @Test
    void rejectsInstallationAlreadyOwnedByAnotherUser() {
        String rawState = "valid-state-for-conflict";
        String expectedHash = GitHubInstallationService.sha256Hex(rawState);

        User otherUser = new User();
        otherUser.setId(OTHER_USER_ID);
        GitHubInstallation existing = new GitHubInstallation();
        existing.setId(7L);
        existing.setInstallationId(INSTALLATION_ID);
        existing.setUser(otherUser);

        when(stateRepository.markStateUsedIfValid(expectedHash, USER_ID, FIXED_NOW)).thenReturn(1);
        when(installationRepository.findByInstallationId(INSTALLATION_ID)).thenReturn(Optional.of(existing));

        assertThatThrownBy(() -> service.completeInstallation(
            new CompleteGitHubInstallRequest(INSTALLATION_ID, rawState)
        ))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.CONFLICT.value());

        verify(appJwtService, never()).generateAppJwt();
        verify(installationRepository, never()).save(any());
        mockServer.verify();
    }

    @Test
    void listsOnlyCurrentUsersInstallations() {
        GitHubInstallation inst = new GitHubInstallation();
        inst.setId(1L);
        inst.setInstallationId(INSTALLATION_ID);
        inst.setUser(currentUser);
        inst.setAccountLogin("abishek-dev");
        inst.setAccountType("User");
        inst.setRepositorySelection("all");
        inst.setCreatedAt(FIXED_NOW);
        inst.setUpdatedAt(FIXED_NOW);

        when(installationRepository.findByUserId(USER_ID)).thenReturn(List.of(inst));

        List<GitHubInstallationResponse> list = service.listInstallations();

        assertThat(list).hasSize(1);
        assertThat(list.get(0).installationId()).isEqualTo(INSTALLATION_ID);
        assertThat(list.get(0).accountLogin()).isEqualTo("abishek-dev");
        verify(installationRepository).findByUserId(USER_ID);
    }

    @Test
    void disconnectVerifiesOwnershipAndCleansUpLinkedRepositoriesFirst() {
        GitHubInstallation inst = new GitHubInstallation();
        inst.setId(42L);
        inst.setInstallationId(INSTALLATION_ID);
        inst.setUser(currentUser);

        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.of(inst));

        service.disconnectInstallation(INSTALLATION_ID);

        InOrder order = inOrder(linkRepository, installationRepository);
        order.verify(linkRepository).deleteByInstallationIdAndInstallationUserId(42L, USER_ID);
        order.verify(installationRepository).delete(inst);
    }

    @Test
    void disconnectRejectsUnownedOrMissingInstallationWith404() {
        when(installationRepository.findByInstallationIdAndUserId(INSTALLATION_ID, USER_ID))
            .thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.disconnectInstallation(INSTALLATION_ID))
            .isInstanceOf(ResponseStatusException.class)
            .extracting(ex -> ((ResponseStatusException) ex).getStatusCode().value())
            .isEqualTo(HttpStatus.NOT_FOUND.value());

        verify(linkRepository, never()).deleteByInstallationIdAndInstallationUserId(any(), any());
        verify(installationRepository, never()).delete(any());
    }
}
