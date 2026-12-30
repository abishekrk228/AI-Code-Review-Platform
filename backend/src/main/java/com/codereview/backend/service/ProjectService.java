package com.codereview.backend.service;

import com.codereview.backend.dto.ProjectRequest;
import com.codereview.backend.dto.ProjectResponse;
import com.codereview.backend.entity.Project;
import com.codereview.backend.entity.User;
import com.codereview.backend.repository.ProjectGitHubRepositoryRepository;
import com.codereview.backend.repository.ProjectRepository;
import com.codereview.backend.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectGitHubRepositoryRepository projectGitHubRepositoryRepository;
    private final UserRepository userRepository;

    public ProjectService(
        ProjectRepository projectRepository,
        ProjectGitHubRepositoryRepository projectGitHubRepositoryRepository,
        UserRepository userRepository
    ) {
        this.projectRepository = projectRepository;
        this.projectGitHubRepositoryRepository = projectGitHubRepositoryRepository;
        this.userRepository = userRepository;
    }

    @Transactional
    public ProjectResponse createProject(ProjectRequest request) {
        User currentUser = getAuthenticatedUser();

        Project project = new Project();
        applyRequestFields(project, request);
        project.setUser(currentUser);

        Project savedProject = projectRepository.save(project);
        return toProjectResponse(savedProject);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> getAllProjects() {
        User currentUser = getAuthenticatedUser();
        return toProjectResponseList(projectRepository.findByUserId(currentUser.getId()));
    }

    @Transactional(readOnly = true)
    public ProjectResponse getProjectById(Long projectId) {
        User currentUser = getAuthenticatedUser();
        Project project = findOwnedProject(projectId, currentUser.getId());
        return toProjectResponse(project);
    }

    @Transactional
    public ProjectResponse updateProject(Long projectId, ProjectRequest request) {
        User currentUser = getAuthenticatedUser();
        Project project = findOwnedProject(projectId, currentUser.getId());

        applyRequestFields(project, request);

        Project updatedProject = projectRepository.save(project);
        return toProjectResponse(updatedProject);
    }

    @Transactional
    public void deleteProject(Long projectId) {
        User currentUser = getAuthenticatedUser();
        Project project = findOwnedProject(projectId, currentUser.getId());
        projectGitHubRepositoryRepository.deleteByProjectIdAndProjectUserId(
            project.getId(),
            currentUser.getId()
        );
        projectGitHubRepositoryRepository.flush();
        projectRepository.delete(project);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> searchProjects(String name) {
        User currentUser = getAuthenticatedUser();
        String query = trimToNull(name);

        List<Project> projects = (query == null)
            ? projectRepository.findByUserId(currentUser.getId())
            : projectRepository.findByUserIdAndNameContainingIgnoreCase(currentUser.getId(), query);

        return toProjectResponseList(projects);
    }

    @Transactional(readOnly = true)
    public List<ProjectResponse> filterProjects(String language, String projectType) {
        User currentUser = getAuthenticatedUser();
        Long userId = currentUser.getId();
        String normalizedLanguage = trimToNull(language);
        String normalizedType = trimToNull(projectType);

        List<Project> projects;
        if (normalizedLanguage != null && normalizedType != null) {
            projects = projectRepository.findByUserIdAndLanguageIgnoreCaseAndProjectTypeIgnoreCase(
                userId,
                normalizedLanguage,
                normalizedType
            );
        } else if (normalizedLanguage != null) {
            projects = projectRepository.findByUserIdAndLanguageIgnoreCase(userId, normalizedLanguage);
        } else if (normalizedType != null) {
            projects = projectRepository.findByUserIdAndProjectTypeIgnoreCase(userId, normalizedType);
        } else {
            projects = projectRepository.findByUserId(userId);
        }

        return toProjectResponseList(projects);
    }

    private User getAuthenticatedUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null
            || !authentication.isAuthenticated()
            || authentication instanceof AnonymousAuthenticationToken
            || authentication.getName() == null
            || authentication.getName().isBlank()) {
            throw new InsufficientAuthenticationException("Authentication is required.");
        }

        String normalizedEmail = authentication.getName().trim().toLowerCase();
        return userRepository.findByEmail(normalizedEmail)
            .orElseThrow(() -> new UsernameNotFoundException("Authenticated user not found."));
    }

    private Project findOwnedProject(Long projectId, Long userId) {
        if (projectId == null) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found.");
        }
        return projectRepository.findByIdAndUserId(projectId, userId)
            .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Project not found."));
    }

    private void applyRequestFields(Project project, ProjectRequest request) {
        project.setName(request.name().trim());
        project.setDescription(trimToNull(request.description()));
        project.setLanguage(trimToNull(request.language()));
        project.setFramework(trimToNull(request.framework()));
        project.setProjectType(trimToNull(request.projectType()));
    }

    private ProjectResponse toProjectResponse(Project project) {
        return new ProjectResponse(
            project.getId(),
            project.getName(),
            project.getDescription(),
            project.getLanguage(),
            project.getFramework(),
            project.getProjectType(),
            project.getCreatedAt(),
            project.getUpdatedAt()
        );
    }

    private List<ProjectResponse> toProjectResponseList(List<Project> projects) {
        return projects.stream()
            .map(this::toProjectResponse)
            .toList();
    }

    private String trimToNull(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
