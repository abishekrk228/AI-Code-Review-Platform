package com.codereview.backend;

import com.codereview.backend.github.GitHubInstallationService;
import com.codereview.backend.github.GitHubRepositoryService;
import com.codereview.backend.github.dto.CompleteGitHubInstallRequest;
import com.codereview.backend.github.dto.GitHubInstallUrlResponse;
import com.codereview.backend.github.dto.GitHubInstallationResponse;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import com.codereview.backend.github.dto.GitHubRepoSummaryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;

import static org.hamcrest.Matchers.hasSize;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class GitHubControllerTest {

    private static final String TEST_EMAIL = "gh_ctrl_test@codereview.local";
    private static final String PASSWORD = "StrongPassword123";
    private static final long INSTALLATION_ID = 424242L;
    private static final Instant FIXED_NOW = Instant.parse("2026-12-31T00:00:00Z");

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @MockitoBean
    private GitHubInstallationService installationService;

    @MockitoBean
    private GitHubRepositoryService repositoryService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    private String registerAndLogin() throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"gh_ctrl_test","email":"%s","password":"%s"}
                    """.formatted(TEST_EMAIL, PASSWORD)))
            .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"%s","password":"%s"}
                    """.formatted(TEST_EMAIL, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("token").asString();
    }

    @Test
    void allGitHubEndpointsRequireJwtAuthentication() throws Exception {
        mockMvc.perform(get("/api/github/install-url"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/github/installations/complete")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"installationId\":123,\"state\":\"abc\"}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/github/installations"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/github/installations/123"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/github/installations/123/repositories"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedUserCanAccessAllGitHubEndpointsAndValidationWorks() throws Exception {
        String token = registerAndLogin();

        // 1. GET /api/github/install-url
        when(installationService.generateInstallUrl())
            .thenReturn(new GitHubInstallUrlResponse(
                "https://github.com/apps/test-app/installations/new?state=opaque",
                FIXED_NOW.plusSeconds(600)
            ));

        mockMvc.perform(get("/api/github/install-url")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.installUrl").value(
                "https://github.com/apps/test-app/installations/new?state=opaque"
            ))
            .andExpect(jsonPath("$.expiresAt").exists());

        // 2. POST /api/github/installations/complete (invalid body -> 400)
        mockMvc.perform(post("/api/github/installations/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"installationId\":0,\"state\":\"\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));

        // 2b. POST /api/github/installations/complete (valid -> 201)
        GitHubInstallationResponse installationResponse = new GitHubInstallationResponse(
            1L,
            INSTALLATION_ID,
            "abishek-dev",
            "User",
            "selected",
            FIXED_NOW,
            FIXED_NOW
        );
        CompleteGitHubInstallRequest req = new CompleteGitHubInstallRequest(INSTALLATION_ID, "valid-state");
        when(installationService.completeInstallation(req)).thenReturn(installationResponse);

        mockMvc.perform(post("/api/github/installations/complete")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"installationId":%d,"state":"valid-state"}
                    """.formatted(INSTALLATION_ID)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.installationId").value(INSTALLATION_ID))
            .andExpect(jsonPath("$.accountLogin").value("abishek-dev"))
            .andExpect(jsonPath("$.token").doesNotExist());

        // 3. GET /api/github/installations
        when(installationService.listInstallations()).thenReturn(List.of(installationResponse));

        mockMvc.perform(get("/api/github/installations")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].installationId").value(INSTALLATION_ID));

        // 4. GET /api/github/installations/{id}/repositories (default pagination + custom)
        GitHubRepoSummaryResponse repo = new GitHubRepoSummaryResponse(
            999L,
            "demo-repo",
            "abishek-dev/demo-repo",
            "Demo repository",
            "Java",
            "main",
            true,
            "https://github.com/abishek-dev/demo-repo",
            "abishek-dev"
        );
        when(repositoryService.listRepositories(INSTALLATION_ID, 2, 10))
            .thenReturn(new GitHubRepoPageResponse(15, 2, 10, List.of(repo)));

        mockMvc.perform(get("/api/github/installations/{id}/repositories", INSTALLATION_ID)
                .param("page", "2")
                .param("perPage", "10")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.totalCount").value(15))
            .andExpect(jsonPath("$.page").value(2))
            .andExpect(jsonPath("$.perPage").value(10))
            .andExpect(jsonPath("$.repositories[0].fullName").value("abishek-dev/demo-repo"))
            .andExpect(jsonPath("$.repositories[0].token").doesNotExist());

        // Invalid path variable -> 400
        mockMvc.perform(get("/api/github/installations/not-a-number/repositories")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));

        // 5. DELETE /api/github/installations/{id} -> 204
        doNothing().when(installationService).disconnectInstallation(INSTALLATION_ID);

        mockMvc.perform(delete("/api/github/installations/{id}", INSTALLATION_ID)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isNoContent());

        verify(installationService).disconnectInstallation(INSTALLATION_ID);

        // Unowned/missing installation disconnect -> 404
        doThrow(new ResponseStatusException(HttpStatus.NOT_FOUND, "GitHub installation not found."))
            .when(installationService).disconnectInstallation(999999L);

        mockMvc.perform(delete("/api/github/installations/999999")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));
    }
}
