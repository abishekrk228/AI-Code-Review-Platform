package com.codereview.backend;

import com.codereview.backend.repository.RevokedTokenRepository;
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
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@Transactional
class AuthSecurityTests {

    private static final String TEST_EMAIL = "security_test@codereview.local";
    private static final String TEST_USERNAME = "security_tester";
    private static final String TEST_PASSWORD = "StrongPassword123";

    @Autowired
    private WebApplicationContext context;

    @Autowired
    private ObjectMapper objectMapper;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private RevokedTokenRepository revokedTokenRepository;

    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        this.mockMvc = MockMvcBuilders.webAppContextSetup(context)
            .apply(springSecurity())
            .build();
    }

    @Test
    void registerIsPublicWithoutToken() throws Exception {
        String body = """
            {"username":"%s","email":"%s","password":"%s"}
            """.formatted(TEST_USERNAME, TEST_EMAIL, TEST_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value(TEST_EMAIL))
            .andExpect(jsonPath("$.username").value(TEST_USERNAME))
            .andExpect(jsonPath("$.password").doesNotExist());

        assertThat(userRepository.existsByEmail(TEST_EMAIL)).isTrue();
    }

    @Test
    void registerIsPublicEvenWithInvalidBearerToken() throws Exception {
        String body = """
            {"username":"%s","email":"%s","password":"%s"}
            """.formatted(TEST_USERNAME, TEST_EMAIL, TEST_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.stale.token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(body))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.email").value(TEST_EMAIL));
    }

    @Test
    void loginIsPublicAndMeAndLogoutRequireValidJwt() throws Exception {
        String registerBody = """
            {"username":"%s","email":"%s","password":"%s"}
            """.formatted(TEST_USERNAME, TEST_EMAIL, TEST_PASSWORD);

        mockMvc.perform(post("/api/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(registerBody))
            .andExpect(status().isCreated());

        // Protected endpoints must reject unauthenticated requests with 401
        mockMvc.perform(get("/api/auth/me"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.path").value("/api/auth/me"));

        mockMvc.perform(post("/api/auth/logout"))
            .andExpect(status().isUnauthorized())
            .andExpect(jsonPath("$.status").value(401))
            .andExpect(jsonPath("$.path").value("/api/auth/logout"));

        // Login succeeds publicly even with a stale Authorization header
        String loginBody = """
            {"email":"%s","password":"%s"}
            """.formatted(TEST_EMAIL, TEST_PASSWORD);

        MvcResult loginResult = mockMvc.perform(post("/api/auth/login")
                .header(HttpHeaders.AUTHORIZATION, "Bearer invalid.stale.token")
                .contentType(MediaType.APPLICATION_JSON)
                .content(loginBody))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.tokenType").value("Bearer"))
            .andExpect(jsonPath("$.user.email").value(TEST_EMAIL))
            .andExpect(jsonPath("$.user.password").doesNotExist())
            .andReturn();

        JsonNode json = objectMapper.readTree(loginResult.getResponse().getContentAsString());
        String token = json.get("token").asString();

        // Protected /me works with valid JWT
        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.email").value(TEST_EMAIL));

        // Protected /logout revokes the JWT
        mockMvc.perform(post("/api/auth/logout")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isOk())
            .andExpect(jsonPath("$.message").value("Logged out successfully."));

        assertThat(revokedTokenRepository.count()).isGreaterThan(0);

        // Replaying revoked JWT must fail with 401
        mockMvc.perform(get("/api/auth/me")
                .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
            .andExpect(status().isUnauthorized());
    }
}
