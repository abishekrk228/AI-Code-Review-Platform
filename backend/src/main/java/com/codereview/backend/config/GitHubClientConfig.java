package com.codereview.backend.config;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
public class GitHubClientConfig {

    public static final String GITHUB_REST_CLIENT_BEAN = "gitHubRestClient";
    private static final String GITHUB_ACCEPT_HEADER = "application/vnd.github+json";
    private static final String GITHUB_API_VERSION_HEADER = "X-GitHub-Api-Version";
    private static final String DEFAULT_USER_AGENT = "AI-Code-Review-Platform";

    @Bean(GITHUB_REST_CLIENT_BEAN)
    public RestClient gitHubRestClient(
        GitHubAppProperties properties,
        @Value("${app.github.api-base-url:https://api.github.com}") String baseUrl,
        @Value("${app.github.api-version:2022-11-28}") String apiVersion,
        @Value("${app.github.connect-timeout-seconds:5}") long connectTimeoutSeconds,
        @Value("${app.github.read-timeout-seconds:10}") long readTimeoutSeconds
    ) {
        if (connectTimeoutSeconds <= 0 || readTimeoutSeconds <= 0) {
            throw new IllegalStateException("GitHub client timeouts must be positive.");
        }

        HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(connectTimeoutSeconds))
            .build();

        JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
        requestFactory.setReadTimeout(Duration.ofSeconds(readTimeoutSeconds));

        String userAgent = (properties.appName() != null && !properties.appName().isBlank())
            ? properties.appName().trim()
            : DEFAULT_USER_AGENT;

        return RestClient.builder()
            .baseUrl(baseUrl.trim())
            .requestFactory(requestFactory)
            .defaultHeader(HttpHeaders.ACCEPT, GITHUB_ACCEPT_HEADER)
            .defaultHeader(GITHUB_API_VERSION_HEADER, apiVersion.trim())
            .defaultHeader(HttpHeaders.USER_AGENT, userAgent)
            .build();
    }
}
