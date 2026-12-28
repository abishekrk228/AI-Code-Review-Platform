package com.codereview.backend.repository;

import com.codereview.backend.entity.Project;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ProjectRepository extends JpaRepository<Project, Long> {

    List<Project> findByUserId(Long userId);

    Optional<Project> findByIdAndUserId(Long id, Long userId);

    List<Project> findByUserIdAndNameContainingIgnoreCase(Long userId, String name);

    List<Project> findByUserIdAndLanguageIgnoreCase(Long userId, String language);

    List<Project> findByUserIdAndProjectTypeIgnoreCase(Long userId, String projectType);

    List<Project> findByUserIdAndLanguageIgnoreCaseAndProjectTypeIgnoreCase(
        Long userId,
        String language,
        String projectType
    );
}
