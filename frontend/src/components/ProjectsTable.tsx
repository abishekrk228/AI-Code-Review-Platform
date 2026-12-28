import { Eye, Pencil, Trash2 } from 'lucide-react';
import { Link } from 'react-router-dom';
import type { Project } from '../types/project';
import { formatProjectDate, getLanguageColor } from '../utils/projectValidation';

interface ProjectsTableProps {
  projects: Project[];
  onEdit: (project: Project) => void;
  onDelete: (project: Project) => void;
}

export function ProjectsTable({ projects, onEdit, onDelete }: ProjectsTableProps) {
  return (
    <div className="table-scroll-wrapper">
      <table className="projects-table">
        <thead>
          <tr>
            <th>Project</th>
            <th>Language</th>
            <th>Framework</th>
            <th>Type</th>
            <th>Created</th>
            <th className="col-actions">Actions</th>
          </tr>
        </thead>
        <tbody>
          {projects.map((project) => (
            <tr key={project.id}>
              <td>
                <div className="table-project-cell">
                  <Link to={`/projects/${project.id}`} className="table-project-link">
                    {project.name}
                  </Link>
                  <span className="table-project-desc">
                    {project.description || 'No description'}
                  </span>
                </div>
              </td>
              <td>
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
              </td>
              <td>{project.framework || <span className="muted-dash">—</span>}</td>
              <td>
                {project.projectType ? (
                  <span className="meta-chip meta-chip-accent">{project.projectType}</span>
                ) : (
                  <span className="muted-dash">—</span>
                )}
              </td>
              <td className="table-date-cell">{formatProjectDate(project.createdAt)}</td>
              <td className="col-actions">
                <div className="table-actions">
                  <Link
                    to={`/projects/${project.id}`}
                    className="icon-action-btn"
                    aria-label={`View ${project.name}`}
                    title="View details"
                  >
                    <Eye size={15} aria-hidden="true" />
                  </Link>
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
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
