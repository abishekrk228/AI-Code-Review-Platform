package com.codereview.backend.repository;

import com.codereview.backend.entity.GitHubInstallation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface GitHubInstallationRepository extends JpaRepository<GitHubInstallation, Long> {

    List<GitHubInstallation> findByUserId(Long userId);

    Optional<GitHubInstallation> findByIdAndUserId(Long id, Long userId);

    Optional<GitHubInstallation> findByInstallationIdAndUserId(Long installationId, Long userId);

    Optional<GitHubInstallation> findByInstallationId(Long installationId);

    boolean existsByInstallationId(Long installationId);
}
