package com.codereview.backend.security;

import com.codereview.backend.entity.User;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

@Service
public class JwtService {

    private final SecretKey signingKey;
    private final long expirationMs;

    public JwtService(JwtProperties jwtProperties) {
        if (jwtProperties.secret() == null || jwtProperties.secret().isBlank()) {
            throw new IllegalStateException(
                "JWT secret is not configured. Set the JWT_SECRET environment variable."
            );
        }
        byte[] keyBytes;
        try {
            keyBytes = Decoders.BASE64.decode(jwtProperties.secret());
        } catch (IllegalArgumentException ex) {
            throw new IllegalStateException("JWT_SECRET must be a valid Base64-encoded string.", ex);
        }
        if (keyBytes.length < 32) {
            throw new IllegalStateException(
                "JWT_SECRET must decode to at least 32 bytes (256 bits) for HMAC-SHA signing."
            );
        }
        this.signingKey = Keys.hmacShaKeyFor(keyBytes);
        this.expirationMs = jwtProperties.expirationMs();
    }

    public String generateToken(User user) {
        Instant now = Instant.now();
        Instant expiry = now.plusMillis(expirationMs);

        return Jwts.builder()
            .id(UUID.randomUUID().toString())
            .subject(user.getEmail())
            .claim("uid", user.getId())
            .claim("username", user.getUsername())
            .issuedAt(Date.from(now))
            .expiration(Date.from(expiry))
            .signWith(signingKey)
            .compact();
    }

    public long getExpirationSeconds() {
        return expirationMs / 1000L;
    }

    public Claims parseClaims(String token) {
        return Jwts.parser()
            .verifyWith(signingKey)
            .build()
            .parseSignedClaims(token)
            .getPayload();
    }

    public String extractEmail(String token) {
        return parseClaims(token).getSubject();
    }

    public String extractJti(String token) {
        return parseClaims(token).getId();
    }

    public Instant extractExpiration(String token) {
        Date exp = parseClaims(token).getExpiration();
        return exp != null ? exp.toInstant() : null;
    }

    public boolean isTokenValid(Claims claims, UserDetails userDetails) {
        if (claims == null || userDetails == null) {
            return false;
        }
        String subject = claims.getSubject();
        Date expiration = claims.getExpiration();
        return subject != null
            && subject.equalsIgnoreCase(userDetails.getUsername())
            && expiration != null
            && expiration.after(new Date());
    }

    public boolean isTokenValid(String token, UserDetails userDetails) {
        try {
            return isTokenValid(parseClaims(token), userDetails);
        } catch (JwtException | IllegalArgumentException ex) {
            return false;
        }
    }
}
