package com.codereview.backend;

import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.User;
import com.codereview.backend.github.GitHubRepositoryService;
import com.codereview.backend.github.dto.GitHubRepoPageResponse;
import com.codereview.backend.github.dto.GitHubRepoSummaryResponse;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import java.util.List;

import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class GitHubRepositoryControllerTest {

    private static final String USER_A_EMAIL = "gh_link_a@codereview.local";
    private static final String USER_B_EMAIL = "gh_link_b@codereview.local";
    private static final String PASSWORD = "StrongPassword123";
    private static final long INSTALLATION_A_ID = 810001L;
    private static final long GITHUB_REPO_ID = 910001L;

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private GitHubInstallationRepository installationRepository;

    @MockitoBean
    private GitHubRepositoryService gitHubRepositoryService;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    private String registerAndLogin(String username, String email) throws Exception {
        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"username":"%s","email":"%s","password":"%s"}
                    """.formatted(username, email, PASSWORD)))
            .andExpect(status().isCreated());

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"email":"%s","password":"%s"}
                    """.formatted(email, PASSWORD)))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("token").asString();
    }

    private long createProject(String token, String name) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"name":"%s","language":"Java"}
                    """.formatted(name)))
            .andExpect(status().isCreated())
            .andReturn();

        return objectMapper.readTree(result.getResponse().getContentAsString()).get("id").asLong();
    }

    private void saveInstallation(String email, long installationId) {
        User user = userRepository.findByEmail(email).orElseThrow();
        GitHubInstallation inst = new GitHubInstallation();
        inst.setInstallationId(installationId);
        inst.setUser(user);
        inst.setAccountLogin("test-account");
        inst.setAccountType("User");
        inst.setRepositorySelection("selected");
        installationRepository.saveAndFlush(inst);
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/projects/1/github-repository"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/projects/1/github-repository")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"installationId\":1,\"githubRepoId\":2}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/projects/1/github-repository"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void linkGetAndUnlinkFlowWithValidationAndCrossUserProtection() throws Exception {
        String tokenA = registerAndLogin("gh_link_a", USER_A_EMAIL);
        String tokenB = registerAndLogin("gh_link_b", USER_B_EMAIL);

        long projectAId = createProject(tokenA, "Project A");
        long projectBId = createProject(tokenB, "Project B");
        saveInstallation(USER_A_EMAIL, INSTALLATION_A_ID);

        GitHubRepoSummaryResponse mockedRepo = new GitHubRepoSummaryResponse(
            GITHUB_REPO_ID,
            "sample-repo",
            "test-account/sample-repo",
            "Sample repository description",
            "Java",
            "main",
            true,
            "https://github.com/test-account/sample-repo",
            "test-account"
        );
        when(gitHubRepositoryService.listRepositories(INSTALLATION_A_ID, 1, 100))
            .thenReturn(new GitHubRepoPageResponse(1, 1, 100, List.of(mockedRepo)));

        // Invalid request body -> 400
        mockMvc.perform(post("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"installationId\":-1,\"githubRepoId\":null}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));

        // User A links repo -> 201 Created
        mockMvc.perform(post("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"installationId":%d,"githubRepoId":%d}
                    """.formatted(INSTALLATION_A_ID, GITHUB_REPO_ID)))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.projectId").value(projectAId))
            .andExpect(jsonPath("$.githubRepoId").value(GITHUB_REPO_ID))
            .andExpect(jsonPath("$.repoFullName").value("test-account/sample-repo"))
            .andExpect(jsonPath("$.description").value("Sample repository description"));

        // User A retrieves linked repo -> 200 OK
        mockMvc.perform(get("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.repoName").value("sample-repo"))
            .andExpect(jsonPath("$.defaultBranch").value("main"))
            .andExpect(jsonPath("$.isPrivate").value(true));

        // User B cannot view, link, or unlink User A's project -> 404
        mockMvc.perform(get("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        // User B cannot use User A's installation on Project B -> 404
        mockMvc.perform(post("/api/projects/{id}/github-repository", projectBId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content("""
                    {"installationId":%d,"githubRepoId":%d}
                    """.formatted(INSTALLATION_A_ID, GITHUB_REPO_ID)))
            .andExpect(status().isNotFound());

        // User A unlinks -> 204 No Content, follow-up GET -> 404
        mockMvc.perform(delete("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/projects/{id}/github-repository", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isNotFound());
    }
}
