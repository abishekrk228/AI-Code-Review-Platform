package com.codereview.backend.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.github")
public record GitHubAppProperties(
        String appId,
        String appName,
        String privateKeyPath
) {
}
