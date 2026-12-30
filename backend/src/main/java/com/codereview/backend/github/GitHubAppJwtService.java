package com.codereview.backend.github;

import com.codereview.backend.config.GitHubAppProperties;
import io.jsonwebtoken.Jwts;
import org.bouncycastle.asn1.pkcs.PKCSObjectIdentifiers;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.PrivateKey;
import java.time.Instant;
import java.util.Date;

@Service
public class GitHubAppJwtService {

    private static final long ISSUED_AT_CLOCK_SKEW_SECONDS = 60L;
    private static final long EXPIRATION_SECONDS = 9L * 60L;

    private final String appId;
    private final PrivateKey privateKey;

    public GitHubAppJwtService(GitHubAppProperties properties) {
        if (properties.appId() == null || properties.appId().isBlank()) {
            throw new IllegalStateException(
                "GitHub App ID is not configured. Set the GITHUB_APP_ID environment variable."
            );
        }
        if (properties.privateKeyPath() == null || properties.privateKeyPath().isBlank()) {
            throw new IllegalStateException(
                "GitHub App private key path is not configured. Set the GITHUB_PRIVATE_KEY_PATH environment variable."
            );
        }

        this.appId = properties.appId().trim();
        this.privateKey = loadRsaPrivateKey(Path.of(properties.privateKeyPath().trim()));
    }

    public String generateAppJwt() {
        Instant now = Instant.now();
        Instant issuedAt = now.minusSeconds(ISSUED_AT_CLOCK_SKEW_SECONDS);
        Instant expiration = now.plusSeconds(EXPIRATION_SECONDS);

        return Jwts.builder()
            .issuer(appId)
            .issuedAt(Date.from(issuedAt))
            .expiration(Date.from(expiration))
            .signWith(privateKey, Jwts.SIG.RS256)
            .compact();
    }

    private PrivateKey loadRsaPrivateKey(Path keyPath) {
        if (!Files.isRegularFile(keyPath) || !Files.isReadable(keyPath)) {
            throw new IllegalStateException(
                "GitHub App private key file is missing or unreadable."
            );
        }

        try (Reader reader = Files.newBufferedReader(keyPath, StandardCharsets.UTF_8);
             PEMParser pemParser = new PEMParser(reader)) {
            Object pemObject = pemParser.readObject();
            if (pemObject == null) {
                throw new IllegalStateException(
                    "GitHub App private key file is empty or does not contain a valid PEM object."
                );
            }

            PrivateKeyInfo privateKeyInfo;
            if (pemObject instanceof PEMKeyPair pemKeyPair) {
                privateKeyInfo = pemKeyPair.getPrivateKeyInfo();
            } else if (pemObject instanceof PrivateKeyInfo keyInfo) {
                privateKeyInfo = keyInfo;
            } else {
                throw new IllegalStateException(
                    "Unsupported PEM object type in GitHub App private key file."
                );
            }

            if (privateKeyInfo == null
                || privateKeyInfo.getPrivateKeyAlgorithm() == null
                || !PKCSObjectIdentifiers.rsaEncryption.equals(
                    privateKeyInfo.getPrivateKeyAlgorithm().getAlgorithm()
                )) {
                throw new IllegalStateException(
                    "GitHub App private key must use the RSA algorithm."
                );
            }

            JcaPEMKeyConverter converter = new JcaPEMKeyConverter();
            PrivateKey key = converter.getPrivateKey(privateKeyInfo);

            if (key == null || !"RSA".equalsIgnoreCase(key.getAlgorithm())) {
                throw new IllegalStateException(
                    "GitHub App private key must use the RSA algorithm."
                );
            }

            return key;
        } catch (IllegalStateException ex) {
            throw ex;
        } catch (IOException ex) {
            throw new IllegalStateException(
                "Failed to read or parse the GitHub App private key file.",
                ex
            );
        }
    }
}
