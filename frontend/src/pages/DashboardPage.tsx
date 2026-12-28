import {
  ArrowRight,
  ArrowUpRight,
  CheckCircle2,
  FolderKanban,
  GitPullRequest,
  Loader2,
  ShieldCheck,
  Sparkles,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { extractApiError, projectService } from '../services/projectService';
import type { Project } from '../types/project';
import { formatProjectDate, getLanguageColor } from '../utils/projectValidation';

export function DashboardPage() {
  const { user } = useAuth();
  const [projects, setProjects] = useState<Project[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [loadError, setLoadError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    projectService
      .getAllProjects()
      .then((data) => {
        if (active) {
          setProjects(data);
        }
      })
      .catch((error) => {
        if (active) {
          setLoadError(extractApiError(error).message);
        }
      })
      .finally(() => {
        if (active) {
          setIsLoading(false);
        }
      });

    return () => {
      active = false;
    };
  }, []);

  const recentProjects = projects.slice(0, 4);

  return (
    <div className="page-container">
      <section className="welcome-card">
        <div>
          <span className="session-badge">
            <CheckCircle2 size={14} aria-hidden="true" />
            JWT Session Verified
          </span>
          <h1 className="welcome-title">Welcome, {user?.username}</h1>
          <p className="welcome-subtitle">
            You are signed in as <strong>{user?.email}</strong>. Manage your code review
            projects and monitor workspace readiness from here.
          </p>
          <div className="welcome-cta-row">
            <Link to="/projects" className="btn btn-primary">
              <FolderKanban size={16} aria-hidden="true" />
              <span>Manage Projects</span>
              <ArrowRight size={16} aria-hidden="true" />
            </Link>
          </div>
        </div>
        <div className="account-summary">
          <div className="summary-row">
            <span>Account ID</span>
            <code>#{user?.id}</code>
          </div>
          <div className="summary-row">
            <span>Total Projects</span>
            <code>{isLoading ? '…' : projects.length}</code>
          </div>
          <div className="summary-row">
            <span>Auth Method</span>
            <code>JWT (Bearer)</code>
          </div>
          <div className="summary-row">
            <span>Password Security</span>
            <code>BCrypt</code>
          </div>
        </div>
      </section>

      <section className="recent-section" aria-label="Recent projects">
        <div className="section-header-row">
          <div>
            <h2 className="section-heading">Your Projects</h2>
            <p className="section-subheading">Quick access to your latest registered projects.</p>
          </div>
          <Link to="/projects" className="section-action-link">
            <span>View all projects</span>
            <ArrowUpRight size={15} aria-hidden="true" />
          </Link>
        </div>

        {isLoading ? (
          <div className="state-card state-card-compact" role="status">
            <Loader2 className="spinner" size={20} aria-hidden="true" />
            <span>Loading projects...</span>
          </div>
        ) : loadError ? (
          <div className="state-card state-card-compact state-error" role="alert">
            <span>{loadError}</span>
          </div>
        ) : recentProjects.length === 0 ? (
          <div className="state-card state-card-compact">
            <span>No projects created yet.</span>
            <Link to="/projects" className="btn btn-secondary">
              Go to Projects
            </Link>
          </div>
        ) : (
          <div className="recent-projects-grid">
            {recentProjects.map((project) => (
              <Link
                key={project.id}
                to={`/projects/${project.id}`}
                className="recent-project-card"
              >
                <div className="recent-project-top">
                  <strong>{project.name}</strong>
                  <ArrowUpRight size={15} aria-hidden="true" />
                </div>
                <p>{project.description || 'No description provided.'}</p>
                <div className="recent-project-footer">
                  {project.language ? (
                    <span className="meta-chip">
                      <span
                        className="lang-dot"
                        style={{ backgroundColor: getLanguageColor(project.language) }}
                        aria-hidden="true"
                      />
                      {project.language}
                    </span>
                  ) : (
                    <span className="muted-dash">—</span>
                  )}
                  <span className="project-date">{formatProjectDate(project.createdAt)}</span>
                </div>
              </Link>
            ))}
          </div>
        )}
      </section>

      <section className="workspace-grid" aria-label="Platform modules">
        <Link to="/projects" className="workspace-card workspace-card-interactive">
          <div className="workspace-icon icon-blue">
            <FolderKanban size={20} aria-hidden="true" />
          </div>
          <h2>Projects</h2>
          <p>Create, search, filter, update, and manage all your code review projects.</p>
          <span className="module-tag module-tag-active">
            {isLoading ? 'Active module' : `${projects.length} total • Open`}
          </span>
        </Link>

        <article className="workspace-card">
          <div className="workspace-icon icon-indigo">
            <GitPullRequest size={20} aria-hidden="true" />
          </div>
          <h2>Pull Request Reviews</h2>
          <p>Review inline suggestions, complexity warnings, and diff summaries in one place.</p>
          <span className="module-tag">Upcoming module</span>
        </article>

        <article className="workspace-card">
          <div className="workspace-icon icon-emerald">
            <ShieldCheck size={20} aria-hidden="true" />
          </div>
          <h2>Security Scans</h2>
          <p>Track detected vulnerabilities, dependency alerts, and remediation guidance.</p>
          <span className="module-tag">Upcoming module</span>
        </article>

        <article className="workspace-card">
          <div className="workspace-icon icon-violet">
            <Sparkles size={20} aria-hidden="true" />
          </div>
          <h2>AI Assistant</h2>
          <p>Ask context-aware questions about code quality, architecture, and test coverage.</p>
          <span className="module-tag">Upcoming module</span>
        </article>
      </section>
    </div>
  );
}
