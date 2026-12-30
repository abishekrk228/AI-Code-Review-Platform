package com.codereview.backend.github;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.ExpectedCount;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class GitHubInstallationTokenServiceTest {

    private static final String BASE_URL = "https://api.github.com";
    private static final long INSTALLATION_ID = 987654L;
    private static final String EXPECTED_URL = BASE_URL + "/app/installations/" + INSTALLATION_ID + "/access_tokens";
    private static final String FAKE_APP_JWT = "fake.app.jwt";
    private static final String FAKE_TOKEN_1 = "fake-install-token-one";
    private static final String FAKE_TOKEN_2 = "fake-install-token-two";

    private GitHubAppJwtService appJwtService;
    private MockRestServiceServer mockServer;
    private MutableClock clock;
    private GitHubInstallationTokenService service;

    @BeforeEach
    void setUp() {
        appJwtService = mock(GitHubAppJwtService.class);
        when(appJwtService.generateAppJwt()).thenReturn(FAKE_APP_JWT);

        clock = new MutableClock(Instant.parse("2026-12-30T18:00:00Z"));

        RestClient.Builder builder = RestClient.builder()
            .baseUrl(BASE_URL)
            .defaultHeader(HttpHeaders.ACCEPT, "application/vnd.github+json")
            .defaultHeader("X-GitHub-Api-Version", "2022-11-28")
            .defaultHeader(HttpHeaders.USER_AGENT, "AI-Code-Review-Platform-Test");

        mockServer = MockRestServiceServer.bindTo(builder).build();
        service = new GitHubInstallationTokenService(appJwtService, builder.build(), clock);
    }

    @Test
    void fetchesParsesAndSendsExpectedHeadersAndEndpoint() {
        String expiresAt = clock.instant().plus(Duration.ofHours(1)).toString();
        String responseJson = """
            {
              "token": "%s",
              "expires_at": "%s",
              "permissions": {"pull_requests": "write", "contents": "read"},
              "repository_selection": "selected"
            }
            """.formatted(FAKE_TOKEN_1, expiresAt);

        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andExpect(method(HttpMethod.POST))
            .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer " + FAKE_APP_JWT))
            .andExpect(header(HttpHeaders.ACCEPT, "application/vnd.github+json"))
            .andExpect(header("X-GitHub-Api-Version", "2022-11-28"))
            .andRespond(withSuccess(responseJson, MediaType.APPLICATION_JSON));

        String token = service.getInstallationAccessToken(INSTALLATION_ID);

        assertThat(token).isEqualTo(FAKE_TOKEN_1);
        verify(appJwtService, times(1)).generateAppJwt();
        mockServer.verify();
    }

    @Test
    void reusesCachedTokenWhileMoreThanFiveMinutesRemain() {
        String expiresAt = clock.instant().plus(Duration.ofHours(1)).toString();
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_1, expiresAt), MediaType.APPLICATION_JSON));

        String first = service.getInstallationAccessToken(INSTALLATION_ID);
        clock.advance(Duration.ofMinutes(54));
        String second = service.getInstallationAccessToken(INSTALLATION_ID);

        assertThat(first).isEqualTo(FAKE_TOKEN_1);
        assertThat(second).isEqualTo(FAKE_TOKEN_1);
        verify(appJwtService, times(1)).generateAppJwt();
        mockServer.verify();
    }

    @Test
    void refreshesCachedTokenWithinFiveMinutesOfExpiration() {
        String firstExpiry = clock.instant().plus(Duration.ofMinutes(30)).toString();
        String secondExpiry = clock.instant().plus(Duration.ofMinutes(90)).toString();

        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_1, firstExpiry), MediaType.APPLICATION_JSON));
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_2, secondExpiry), MediaType.APPLICATION_JSON));

        String first = service.getInstallationAccessToken(INSTALLATION_ID);
        clock.advance(Duration.ofMinutes(25)); // Exactly 5 minutes remaining -> must refresh
        String second = service.getInstallationAccessToken(INSTALLATION_ID);

        assertThat(first).isEqualTo(FAKE_TOKEN_1);
        assertThat(second).isEqualTo(FAKE_TOKEN_2);
        verify(appJwtService, times(2)).generateAppJwt();
        mockServer.verify();
    }

    @Test
    void rejectsBlankTokenAndDoesNotCacheIt() {
        String expiresAt = clock.instant().plus(Duration.ofHours(1)).toString();
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson("   ", expiresAt), MediaType.APPLICATION_JSON));
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_1, expiresAt), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.getInstallationAccessToken(INSTALLATION_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("blank installation token");

        String recovered = service.getInstallationAccessToken(INSTALLATION_ID);
        assertThat(recovered).isEqualTo(FAKE_TOKEN_1);
        mockServer.verify();
    }

    @Test
    void rejectsMissingOrInvalidExpiration() {
        String missingExpJson = """
            {"token": "%s"}
            """.formatted(FAKE_TOKEN_1);

        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(missingExpJson, MediaType.APPLICATION_JSON));
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_1, "not-a-timestamp"), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.getInstallationAccessToken(INSTALLATION_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("missing installation token expiration");

        assertThatThrownBy(() -> service.getInstallationAccessToken(INSTALLATION_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("invalid installation token expiration");

        mockServer.verify();
    }

    @Test
    void handlesGitHubHttpErrorsWithoutExposingRawResponseBody() {
        String secretBody = "{\"message\":\"sensitive-upstream-detail\"}";
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withStatus(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(secretBody));

        assertThatThrownBy(() -> service.getInstallationAccessToken(INSTALLATION_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("401")
            .hasMessageNotContaining("sensitive-upstream-detail")
            .hasMessageNotContaining(FAKE_APP_JWT);

        mockServer.verify();
    }

    @Test
    void handlesNetworkFailuresAndDoesNotCacheFailures() {
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withException(new IOException("Connection reset")));

        String expiresAt = clock.instant().plus(Duration.ofHours(1)).toString();
        mockServer.expect(ExpectedCount.once(), requestTo(EXPECTED_URL))
            .andRespond(withSuccess(tokenJson(FAKE_TOKEN_1, expiresAt), MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> service.getInstallationAccessToken(INSTALLATION_ID))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("Unable to reach GitHub API")
            .hasCauseInstanceOf(ResourceAccessException.class);

        String recovered = service.getInstallationAccessToken(INSTALLATION_ID);
        assertThat(recovered).isEqualTo(FAKE_TOKEN_1);
        mockServer.verify();
    }

    @Test
    void rejectsNonPositiveInstallationId() {
        assertThatThrownBy(() -> service.getInstallationAccessToken(0))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> service.getInstallationAccessToken(-5))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void concurrentRequestsForSameInstallationTriggerOnlyOneTokenFetch() throws Exception {
        AtomicInteger callCount = new AtomicInteger(0);
        String expiresAt = clock.instant().plus(Duration.ofHours(1)).toString();

        RestClient.Builder builder = RestClient.builder()
            .baseUrl(BASE_URL)
            .requestInterceptor((request, body, execution) -> {
                callCount.incrementAndGet();
                try {
                    Thread.sleep(100);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
                return new SimpleJsonClientHttpResponse(tokenJson(FAKE_TOKEN_1, expiresAt));
            });

        GitHubInstallationTokenService concurrentService =
            new GitHubInstallationTokenService(appJwtService, builder.build(), clock);

        int threads = 8;
        CountDownLatch ready = new CountDownLatch(threads);
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService executor = Executors.newFixedThreadPool(threads);

        try {
            List<Callable<String>> tasks = java.util.Collections.nCopies(threads, () -> {
                ready.countDown();
                start.await(5, TimeUnit.SECONDS);
                return concurrentService.getInstallationAccessToken(INSTALLATION_ID);
            });

            List<Future<String>> futures = tasks.stream().map(executor::submit).toList();
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();

            for (Future<String> future : futures) {
                assertThat(future.get(5, TimeUnit.SECONDS)).isEqualTo(FAKE_TOKEN_1);
            }
        } finally {
            executor.shutdownNow();
        }

        assertThat(callCount.get()).isEqualTo(1);
        verify(appJwtService, times(1)).generateAppJwt();
    }

    private String tokenJson(String token, String expiresAt) {
        return """
            {"token":"%s","expires_at":"%s"}
            """.formatted(token, expiresAt);
    }

    private static final class MutableClock extends Clock {
        private Instant current;

        private MutableClock(Instant initial) {
            this.current = initial;
        }

        void advance(Duration duration) {
            this.current = this.current.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return current;
        }
    }

    private static final class SimpleJsonClientHttpResponse
        implements org.springframework.http.client.ClientHttpResponse {

        private final byte[] bytes;
        private final HttpHeaders headers = new HttpHeaders();

        private SimpleJsonClientHttpResponse(String body) {
            this.bytes = body.getBytes(java.nio.charset.StandardCharsets.UTF_8);
            this.headers.setContentType(MediaType.APPLICATION_JSON);
        }

        @Override
        public HttpStatus getStatusCode() {
            return HttpStatus.OK;
        }

        @Override
        public String getStatusText() {
            return "OK";
        }

        @Override
        public void close() {
        }

        @Override
        public java.io.InputStream getBody() {
            return new java.io.ByteArrayInputStream(bytes);
        }

        @Override
        public HttpHeaders getHeaders() {
            return headers;
        }
    }
}
