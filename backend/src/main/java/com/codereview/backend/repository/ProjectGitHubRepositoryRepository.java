package com.codereview.backend.repository;

import com.codereview.backend.entity.ProjectGitHubRepository;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectGitHubRepositoryRepository extends JpaRepository<ProjectGitHubRepository, Long> {

    Optional<ProjectGitHubRepository> findByProjectIdAndProjectUserId(Long projectId, Long userId);

    List<ProjectGitHubRepository> findByInstallationIdAndInstallationUserId(
        Long installationId,
        Long userId
    );

    List<ProjectGitHubRepository> findByProjectUserId(Long userId);

    boolean existsByGithubRepoIdAndProjectIdNot(Long githubRepoId, Long projectId);

    void deleteByProjectIdAndProjectUserId(Long projectId, Long userId);

    void deleteByInstallationIdAndInstallationUserId(Long installationId, Long userId);
}
