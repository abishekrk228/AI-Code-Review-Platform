import { ArrowUpRight, Calendar, Layers, Pencil, Trash2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { Project } from '../types/project';
import { formatProjectDate, getLanguageColor } from '../utils/projectValidation';

interface ProjectCardProps {
  project: Project;
  onEdit: (project: Project) => void;
  onDelete: (project: Project) => void;
}

export function ProjectCard({ project, onEdit, onDelete }: ProjectCardProps) {
  const langColor = getLanguageColor(project.language);

  return (
    <article className="project-card">
      <div className="project-card-top">
        <div className="project-card-title-block">
          <Link to={`/projects/${project.id}`} className="project-card-title">
            {project.name}
          </Link>
          <span className="project-id-badge">#{project.id}</span>
        </div>

        <div className="project-card-actions">
          <button
            type="button"
            className="icon-action-btn"
            onClick={() => onEdit(project)}
            aria-label={`Edit ${project.name}`}
            title="Edit project"
          >
            <Pencil size={15} aria-hidden="true" />
          </button>
          <button
            type="button"
            className="icon-action-btn icon-action-danger"
            onClick={() => onDelete(project)}
            aria-label={`Delete ${project.name}`}
            title="Delete project"
          >
            <Trash2 size={15} aria-hidden="true" />
          </button>
        </div>
      </div>

      <p className={`project-card-desc ${!project.description ? 'is-empty' : ''}`}>
        {project.description || 'No description provided.'}
      </p>

      <div className="project-meta-chips">
        {project.language && (
          <span className="meta-chip">
            <span
              className="lang-dot"
              style={{ backgroundColor: langColor }}
              aria-hidden="true"
            />
            {project.language}
          </span>
        )}
        {project.framework && (
          <span className="meta-chip">
            <Layers size={12} aria-hidden="true" />
            {project.framework}
          </span>
        )}
        {project.projectType && (
          <span className="meta-chip meta-chip-accent">{project.projectType}</span>
        )}
      </div>

      <div className="project-card-footer">
        <span className="project-date">
          <Calendar size={13} aria-hidden="true" />
          {formatProjectDate(project.createdAt)}
        </span>

        <Link to={`/projects/${project.id}`} className="project-open-link">
          <span>View Details</span>
          <ArrowUpRight size={14} aria-hidden="true" />
        </Link>
      </div>
    </article>
  );
}
