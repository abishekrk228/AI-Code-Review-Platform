package com.codereview.backend.github;

import com.codereview.backend.config.GitHubAppProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jws;
import io.jsonwebtoken.Jwts;
import org.bouncycastle.asn1.pkcs.PrivateKeyInfo;
import org.bouncycastle.asn1.pkcs.RSAPrivateKey;
import org.bouncycastle.openssl.PEMKeyPair;
import org.bouncycastle.openssl.PEMParser;
import org.bouncycastle.openssl.jcajce.JcaPEMKeyConverter;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.util.io.pem.PemObject;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.interfaces.RSAPrivateCrtKey;
import java.security.spec.RSAPublicKeySpec;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

class GitHubAppJwtServiceTest {

    @TempDir
    Path tempDir;

    @Test
    void generatesValidRs256JwtFromPkcs8RsaKey() throws Exception {
        KeyPair keyPair = generateRsaKeyPair();
        Path pemFile = tempDir.resolve("test-pkcs8-key.pem");
        try (Writer writer = Files.newBufferedWriter(pemFile, StandardCharsets.UTF_8);
             JcaPEMWriter pemWriter = new JcaPEMWriter(writer)) {
            pemWriter.writeObject(keyPair.getPrivate());
        }

        String appId = "123456";
        GitHubAppJwtService service = new GitHubAppJwtService(
            new GitHubAppProperties(appId, "test-app", pemFile.toString())
        );

        assertValidAppJwt(service.generateAppJwt(), keyPair.getPublic(), appId);
    }

    @Test
    void generatesValidRs256JwtFromPkcs1PemKeyPair() throws Exception {
        KeyPair keyPair = generateRsaKeyPair();
        RSAPrivateCrtKey rsaPrivate = (RSAPrivateCrtKey) keyPair.getPrivate();
        RSAPrivateKey pkcs1Key = new RSAPrivateKey(
            rsaPrivate.getModulus(),
            rsaPrivate.getPublicExponent(),
            rsaPrivate.getPrivateExponent(),
            rsaPrivate.getPrimeP(),
            rsaPrivate.getPrimeQ(),
            rsaPrivate.getPrimeExponentP(),
            rsaPrivate.getPrimeExponentQ(),
            rsaPrivate.getCrtCoefficient()
        );

        Path pemFile = tempDir.resolve("test-pkcs1-key.pem");
        try (Writer writer = Files.newBufferedWriter(pemFile, StandardCharsets.UTF_8);
             JcaPEMWriter pemWriter = new JcaPEMWriter(writer)) {
            pemWriter.writeObject(new PemObject("RSA PRIVATE KEY", pkcs1Key.getEncoded()));
        }

        String appId = "654321";
        GitHubAppJwtService service = new GitHubAppJwtService(
            new GitHubAppProperties(appId, "test-app", pemFile.toString())
        );

        assertValidAppJwt(service.generateAppJwt(), keyPair.getPublic(), appId);
    }

    @Test
    void generatesValidRs256JwtFromLocalEnvConfigurationWhenPresent() throws Exception {
        Path envFile = Path.of(".env");
        assumeTrue(Files.isRegularFile(envFile), "Local .env file not present; skipping local key check.");

        Map<String, String> env = loadDotEnv(envFile);
        String appId = env.get("GITHUB_APP_ID");
        String appName = env.get("GITHUB_APP_NAME");
        String keyPathStr = env.get("GITHUB_PRIVATE_KEY_PATH");

        assumeTrue(
            appId != null && !appId.isBlank() && keyPathStr != null && !keyPathStr.isBlank(),
            "GitHub App properties not set in .env; skipping local key check."
        );

        Path keyPath = Path.of(keyPathStr.trim());
        assumeTrue(Files.isRegularFile(keyPath), "Configured private key file not present.");

        PublicKey derivedPublicKey = deriveRsaPublicKey(keyPath);
        GitHubAppJwtService service = new GitHubAppJwtService(
            new GitHubAppProperties(appId, appName, keyPathStr)
        );

        assertValidAppJwt(service.generateAppJwt(), derivedPublicKey, appId.trim());
    }

    @Test
    void rejectsBlankAppIdOrMissingKeyPath() {
        assertThatThrownBy(() -> new GitHubAppJwtService(
            new GitHubAppProperties("  ", "app", tempDir.resolve("unused.pem").toString())
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("GitHub App ID");

        assertThatThrownBy(() -> new GitHubAppJwtService(
            new GitHubAppProperties("12345", "app", " ")
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("private key path");
    }

    @Test
    void rejectsMissingKeyFile() {
        Path missing = tempDir.resolve("does-not-exist.pem");
        assertThatThrownBy(() -> new GitHubAppJwtService(
            new GitHubAppProperties("12345", "app", missing.toString())
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("missing or unreadable");
    }

    @Test
    void rejectsNonRsaPrivateKey() throws Exception {
        KeyPairGenerator ecGenerator = KeyPairGenerator.getInstance("EC");
        ecGenerator.initialize(256);
        KeyPair ecKeyPair = ecGenerator.generateKeyPair();

        Path ecPemFile = tempDir.resolve("ec-key.pem");
        try (Writer writer = Files.newBufferedWriter(ecPemFile, StandardCharsets.UTF_8);
             JcaPEMWriter pemWriter = new JcaPEMWriter(writer)) {
            pemWriter.writeObject(ecKeyPair.getPrivate());
        }

        assertThatThrownBy(() -> new GitHubAppJwtService(
            new GitHubAppProperties("12345", "app", ecPemFile.toString())
        ))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("RSA");
    }

    private void assertValidAppJwt(String jwt, PublicKey publicKey, String expectedAppId) {
        assertThat(jwt).isNotBlank();

        Instant before = Instant.now();
        Jws<Claims> parsed = Jwts.parser()
            .verifyWith(publicKey)
            .build()
            .parseSignedClaims(jwt);
        Instant after = Instant.now();

        assertThat(parsed.getHeader().getAlgorithm()).isEqualTo("RS256");

        Claims claims = parsed.getPayload();
        assertThat(claims.getIssuer()).isEqualTo(expectedAppId);

        long expectedMinIat = before.minusSeconds(65).getEpochSecond();
        long expectedMaxIat = after.minusSeconds(55).getEpochSecond();
        long expectedMinExp = before.plusSeconds(9 * 60 - 5).getEpochSecond();
        long expectedMaxExp = after.plusSeconds(9 * 60 + 5).getEpochSecond();

        assertThat(claims.getIssuedAt().toInstant().getEpochSecond())
            .isBetween(expectedMinIat, expectedMaxIat);
        assertThat(claims.getExpiration().toInstant().getEpochSecond())
            .isBetween(expectedMinExp, expectedMaxExp);
    }

    private KeyPair generateRsaKeyPair() throws Exception {
        KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
        generator.initialize(2048);
        return generator.generateKeyPair();
    }

    private PublicKey deriveRsaPublicKey(Path keyPath) throws Exception {
        try (Reader reader = Files.newBufferedReader(keyPath, StandardCharsets.UTF_8);
             PEMParser pemParser = new PEMParser(reader)) {
            Object pemObject = pemParser.readObject();
            JcaPEMKeyConverter converter = new JcaPEMKeyConverter();

            if (pemObject instanceof PEMKeyPair pemKeyPair) {
                return converter.getKeyPair(pemKeyPair).getPublic();
            }
            if (pemObject instanceof PrivateKeyInfo privateKeyInfo) {
                PrivateKey privateKey = converter.getPrivateKey(privateKeyInfo);
                RSAPrivateCrtKey rsaKey = (RSAPrivateCrtKey) privateKey;
                return KeyFactory.getInstance("RSA").generatePublic(
                    new RSAPublicKeySpec(rsaKey.getModulus(), rsaKey.getPublicExponent())
                );
            }
            throw new IllegalStateException("Unsupported PEM object type in test key derivation.");
        }
    }

    private Map<String, String> loadDotEnv(Path envFile) throws IOException {
        Map<String, String> values = new HashMap<>();
        for (String line : Files.readAllLines(envFile, StandardCharsets.UTF_8)) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            int eq = trimmed.indexOf('=');
            if (eq > 0) {
                String key = trimmed.substring(0, eq).trim();
                String value = trimmed.substring(eq + 1).trim();
                values.put(key, value);
            }
        }
        return values;
    }
}
