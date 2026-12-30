package com.codereview.backend;

import com.codereview.backend.entity.GitHubInstallation;
import com.codereview.backend.entity.Project;
import com.codereview.backend.entity.ProjectGitHubRepository;
import com.codereview.backend.entity.User;
import com.codereview.backend.repository.GitHubInstallationRepository;
import com.codereview.backend.repository.ProjectGitHubRepositoryRepository;
import com.codereview.backend.repository.ProjectRepository;
import com.codereview.backend.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.WebApplicationContext;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.hasSize;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class ProjectControllerTests {

    private static final String USER_A_EMAIL = "proj_user_a@codereview.local";
    private static final String USER_B_EMAIL = "proj_user_b@codereview.local";
    private static final String PASSWORD = "StrongPassword123";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private ProjectRepository projectRepository;

    @Autowired
    private GitHubInstallationRepository installationRepository;

    @Autowired
    private ProjectGitHubRepositoryRepository projectGitHubRepositoryRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    private String registerAndLogin(String username, String email) throws Exception {
        String registerBody = """
            {"username":"%s","email":"%s","password":"%s"}
            """.formatted(username, email, PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody))
            .andExpect(status().isCreated());

        String loginBody = """
            {"email":"%s","password":"%s"}
            """.formatted(email, PASSWORD);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginBody))
            .andExpect(status().isOk())
            .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        return json.get("token").asString();
    }

    private long createProject(
        String token,
        String name,
        String description,
        String language,
        String framework,
        String projectType
    ) throws Exception {
        String body = """
            {
              "name": "%s",
              "description": "%s",
              "language": "%s",
              "framework": "%s",
              "projectType": "%s"
            }
            """.formatted(name, description, language, framework, projectType);

        MvcResult result = mockMvc.perform(post("/api/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.name").value(name))
            .andExpect(jsonPath("$.createdAt").exists())
            .andExpect(jsonPath("$.updatedAt").exists())
            .andExpect(jsonPath("$.user").doesNotExist())
            .andReturn();

        JsonNode json = objectMapper.readTree(result.getResponse().getContentAsString());
        return json.get("id").asLong();
    }

    @Test
    void crudSearchAndFilterWorkForAuthenticatedOwner() throws Exception {
        String tokenA = registerAndLogin("proj_user_a", USER_A_EMAIL);

        // 1. Create projects
        long javaWebId = createProject(
            tokenA,
            "Java Review API",
            "Spring Boot backend service",
            "Java",
            "Spring Boot",
            "Web"
        );
        createProject(
            tokenA,
            "Python Analyzer",
            "Static analysis script",
            "Python",
            "FastAPI",
            "CLI"
        );

        // 2. Get all projects
        mockMvc.perform(get("/api/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(2)));

        // 3. Get project by ID
        mockMvc.perform(get("/api/projects/{id}", javaWebId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.id").value(javaWebId))
            .andExpect(jsonPath("$.language").value("Java"));

        // 6. Search by name (case-insensitive partial)
        mockMvc.perform(get("/api/projects/search")
                .param("name", "java")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].id").value(javaWebId));

        // 7a. Filter by language only
        mockMvc.perform(get("/api/projects/filter")
                .param("language", "python")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].name").value("Python Analyzer"));

        // 7b. Filter by projectType only
        mockMvc.perform(get("/api/projects/filter")
                .param("projectType", "web")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].id").value(javaWebId));

        // 7c. Filter by both language and projectType
        mockMvc.perform(get("/api/projects/filter")
                .param("language", "Java")
                .param("projectType", "Web")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(1)))
            .andExpect(jsonPath("$[0].id").value(javaWebId));

        // 4. Update owned project
        String updateBody = """
            {
              "name": "Java Review API v2",
              "description": "Updated description",
              "language": "Java",
              "framework": "Spring Boot 4",
              "projectType": "Backend"
            }
            """;

        mockMvc.perform(put("/api/projects/{id}", javaWebId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA)
                .contentType(MediaType.APPLICATION_JSON)
                .content(updateBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("Java Review API v2"))
            .andExpect(jsonPath("$.framework").value("Spring Boot 4"))
            .andExpect(jsonPath("$.projectType").value("Backend"));

        // 5. Delete owned project -> 204 No Content, subsequent GET -> 404 Not Found
        mockMvc.perform(delete("/api/projects/{id}", javaWebId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isNoContent());

        mockMvc.perform(get("/api/projects/{id}", javaWebId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404))
            .andExpect(jsonPath("$.message").value("Project not found."));
    }

    @Test
    void unauthenticatedRequestsReturn401() throws Exception {
        mockMvc.perform(get("/api/projects"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401));

        mockMvc.perform(post("/api/projects")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test\"}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/projects/search").param("name", "java"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/projects/filter").param("language", "Java"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/projects/1"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(put("/api/projects/1")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Test\"}"))
            .andExpect(status().isUnauthorized());

        mockMvc.perform(delete("/api/projects/1"))
            .andExpect(status().isUnauthorized());
    }

    @Test
    void crossUserAccessIsBlockedWith404() throws Exception {
        String tokenA = registerAndLogin("proj_user_a", USER_A_EMAIL);
        String tokenB = registerAndLogin("proj_user_b", USER_B_EMAIL);

        long projectAId = createProject(
            tokenA,
            "User A Private Project",
            "Should not be visible to User B",
            "Java",
            "Spring Boot",
            "Web"
        );

        // User B list, search, and filter return empty
        mockMvc.perform(get("/api/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/projects/search")
                .param("name", "Private")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));

        mockMvc.perform(get("/api/projects/filter")
                .param("language", "Java")
                .param("projectType", "Web")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$", hasSize(0)));

        // User B GET/PUT/DELETE by ID -> 404 Not Found
        mockMvc.perform(get("/api/projects/{id}", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isNotFound())
            .andExpect(jsonPath("$.status").value(404));

        mockMvc.perform(put("/api/projects/{id}", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"Hijacked\"}"))
            .andExpect(status().isNotFound());

        mockMvc.perform(delete("/api/projects/{id}", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        // User A's project remains intact
        mockMvc.perform(get("/api/projects/{id}", projectAId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.name").value("User A Private Project"));
    }

    @Test
    void invalidProjectNameAndInvalidIdReturn400() throws Exception {
        String token = registerAndLogin("proj_user_a", USER_A_EMAIL);

        mockMvc.perform(post("/api/projects")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"   \",\"language\":\"Java\"}"))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400))
            .andExpect(jsonPath("$.fieldErrors.name").value("Project name is required"));

        mockMvc.perform(get("/api/projects/not-a-number")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isBadRequest())
            .andExpect(jsonPath("$.status").value(400));
    }

    @Test
    void deletingProjectWithLinkedRepositoryRemovesLinkAndPreservesInstallation() throws Exception {
        String tokenA = registerAndLogin("proj_user_a", USER_A_EMAIL);
        String tokenB = registerAndLogin("proj_user_b", USER_B_EMAIL);

        long projectId = createProject(
            tokenA,
            "Linked Project",
            "Has a linked GitHub repository",
            "Java",
            "Spring Boot",
            "Web"
        );

        User owner = userRepository.findByEmail(USER_A_EMAIL).orElseThrow();
        Project project = projectRepository.findByIdAndUserId(projectId, owner.getId()).orElseThrow();

        GitHubInstallation installation = new GitHubInstallation();
        installation.setInstallationId(612345L);
        installation.setUser(owner);
        installation.setAccountLogin("owner-gh");
        installation.setAccountType("User");
        installation.setRepositorySelection("selected");
        installation = installationRepository.saveAndFlush(installation);

        ProjectGitHubRepository link = new ProjectGitHubRepository();
        link.setProject(project);
        link.setInstallation(installation);
        link.setGithubRepoId(712345L);
        link.setRepoName("linked-repo");
        link.setRepoFullName("owner-gh/linked-repo");
        link.setDefaultBranch("main");
        link.setPrivate(true);
        link.setHtmlUrl("https://github.com/owner-gh/linked-repo");
        link.setLanguage("Java");
        projectGitHubRepositoryRepository.saveAndFlush(link);

        // Another user cannot delete the project or its linked repository
        mockMvc.perform(delete("/api/projects/{id}", projectId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenB))
            .andExpect(status().isNotFound());

        assertThat(projectRepository.findByIdAndUserId(projectId, owner.getId())).isPresent();
        assertThat(projectGitHubRepositoryRepository.findByProjectIdAndProjectUserId(projectId, owner.getId()))
            .isPresent();

        // Owner deletes project -> 204, link removed, installation preserved
        mockMvc.perform(delete("/api/projects/{id}", projectId)
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + tokenA))
            .andExpect(status().isNoContent());

        assertThat(projectRepository.findByIdAndUserId(projectId, owner.getId())).isEmpty();
        assertThat(projectGitHubRepositoryRepository.findByProjectIdAndProjectUserId(projectId, owner.getId()))
            .isEmpty();
        assertThat(installationRepository.findByInstallationIdAndUserId(612345L, owner.getId()))
            .isPresent();
    }
}
