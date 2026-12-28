package com.codereview.backend.service;

import com.codereview.backend.dto.AuthResponse;
import com.codereview.backend.dto.LoginRequest;
import com.codereview.backend.dto.RegisterRequest;
import com.codereview.backend.dto.UserResponse;
import com.codereview.backend.entity.RevokedToken;
import com.codereview.backend.entity.User;
import com.codereview.backend.exception.EmailAlreadyExistsException;
import com.codereview.backend.repository.RevokedTokenRepository;
import com.codereview.backend.repository.UserRepository;
import com.codereview.backend.security.JwtService;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.Date;

@Service
public class UserService {

    private static final String BEARER_PREFIX = "Bearer ";

    private final UserRepository userRepository;
    private final RevokedTokenRepository revokedTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final JwtService jwtService;

    public UserService(
        UserRepository userRepository,
        RevokedTokenRepository revokedTokenRepository,
        PasswordEncoder passwordEncoder,
        AuthenticationManager authenticationManager,
        JwtService jwtService
    ) {
        this.userRepository = userRepository;
        this.revokedTokenRepository = revokedTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.authenticationManager = authenticationManager;
        this.jwtService = jwtService;
    }

    @Transactional
    public User registerUser(RegisterRequest request) {
        String normalizedEmail = normalizeEmail(request.email());
        String trimmedUsername = request.username().trim();

        if (userRepository.existsByEmail(normalizedEmail)) {
            throw new EmailAlreadyExistsException("Email is already registered.");
        }

        User user = new User();
        user.setUsername(trimmedUsername);
        user.setEmail(normalizedEmail);
        user.setPassword(passwordEncoder.encode(request.password()));

        return userRepository.save(user);
    }

    public AuthResponse login(LoginRequest request) {
        String normalizedEmail = normalizeEmail(request.email());

        Authentication authentication = authenticationManager.authenticate(
            new UsernamePasswordAuthenticationToken(normalizedEmail, request.password())
        );

        User user = getUserByEmail(authentication.getName());
        String token = jwtService.generateToken(user);

        return new AuthResponse(
            token,
            "Bearer",
            jwtService.getExpirationSeconds(),
            toUserResponse(user)
        );
    }

    public User getUserByEmail(String email) {
        String normalizedEmail = normalizeEmail(email);
        return userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new UsernameNotFoundException("User not found."));
    }

    @Transactional
    public void logout(String authorizationHeader) {
        if (authorizationHeader == null || !authorizationHeader.startsWith(BEARER_PREFIX)) {
            return;
        }
        String token = authorizationHeader.substring(BEARER_PREFIX.length()).trim();
        if (token.isEmpty()) {
            return;
        }

        try {
            Claims claims = jwtService.parseClaims(token);
            String jti = claims.getId();
            Date expiration = claims.getExpiration();
            Instant now = Instant.now();

            revokedTokenRepository.deleteByExpiresAtBefore(now);

            if (jti != null && expiration != null && !revokedTokenRepository.existsById(jti)) {
                revokedTokenRepository.save(new RevokedToken(jti, expiration.toInstant(), now));
            }
        } catch (JwtException | IllegalArgumentException ex) {
            // Invalid or already-expired token needs no revocation entry.
        }
    }

    public UserResponse toUserResponse(User user) {
        return new UserResponse(user.getId(), user.getUsername(), user.getEmail());
    }

    private String normalizeEmail(String email) {
        return email == null ? "" : email.trim().toLowerCase();
    }
}
