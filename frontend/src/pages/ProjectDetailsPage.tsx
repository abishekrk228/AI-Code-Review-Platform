import {
  ArrowLeft,
  Calendar,
  Clock,
  FolderSearch,
  Hash,
  Layers,
  Loader2,
  Pencil,
  Tag,
  Trash2,
} from 'lucide-react';
import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { DeleteProjectModal } from '../components/DeleteProjectModal';
import { NotificationBanner } from '../components/NotificationBanner';
import { ProjectFormModal } from '../components/ProjectFormModal';
import { extractApiError, projectService } from '../services/projectService';
import type { Project } from '../types/project';
import { formatProjectDate, getLanguageColor } from '../utils/projectValidation';

export function ProjectDetailsPage() {
  const { id } = useParams<{ id: string }>();
  const navigate = useNavigate();

  const numericId = id && /^\d+$/.test(id) ? Number(id) : null;

  const [project, setProject] = useState<Project | null>(null);
  const [isLoading, setIsLoading] = useState(true);
  const [errorMessage, setErrorMessage] = useState<string | null>(null);
  const [isNotFound, setIsNotFound] = useState(false);

  const [notice, setNotice] = useState<{ type: 'success' | 'error'; message: string } | null>(null);
  const [isEditOpen, setIsEditOpen] = useState(false);
  const [isDeleteOpen, setIsDeleteOpen] = useState(false);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const fetchProject = useCallback(async () => {
    if (numericId === null || !Number.isSafeInteger(numericId) || numericId <= 0) {
      setIsLoading(false);
      setIsNotFound(true);
      setErrorMessage('The requested project ID is invalid.');
      return;
    }

    setIsLoading(true);
    setErrorMessage(null);
    setIsNotFound(false);

    try {
      const data = await projectService.getProjectById(numericId);
      setProject(data);
    } catch (error) {
      const parsed = extractApiError(error);
      setIsNotFound(parsed.status === 404);
      setErrorMessage(
        parsed.status === 404
          ? 'This project does not exist or you do not have access to view it.'
          : parsed.message
      );
    } finally {
      setIsLoading(false);
    }
  }, [numericId]);

  useEffect(() => {
    void fetchProject();
  }, [fetchProject]);

  const handleEditSuccess = (updated: Project) => {
    setProject(updated);
    setIsEditOpen(false);
    setNotice({
      type: 'success',
      message: `Project "${updated.name}" updated successfully.`,
    });
  };

  const handleConfirmDelete = async () => {
    if (!project || isDeleting) return;
    setIsDeleting(true);
    setDeleteError(null);

    try {
      const deletedName = project.name;
      await projectService.deleteProject(project.id);
      setIsDeleteOpen(false);
      navigate('/projects', {
        replace: true,
        state: {
          notice: {
            type: 'success',
            message: `Project "${deletedName}" was deleted.`,
          },
        },
      });
    } catch (error) {
      setDeleteError(extractApiError(error).message);
    } finally {
      setIsDeleting(false);
    }
  };

  return (
    <div className="page-container">
      <div className="details-nav-row">
        <Link to="/projects" className="back-link">
          <ArrowLeft size={16} aria-hidden="true" />
          <span>Back to Projects</span>
        </Link>
      </div>

      {notice && (
        <NotificationBanner
          type={notice.type}
          message={notice.message}
          onDismiss={() => setNotice(null)}
        />
      )}

      {isLoading ? (
        <div className="state-card" role="status" aria-live="polite">
          <Loader2 className="spinner state-spinner" size={28} aria-hidden="true" />
          <p className="state-title">Loading project details...</p>
        </div>
      ) : errorMessage || !project ? (
        <div className="state-card">
          <span className="empty-icon-circle" aria-hidden="true">
            <FolderSearch size={26} />
          </span>
          <h1 className="state-title">
            {isNotFound ? 'Project Not Found' : 'Unable to Load Project'}
          </h1>
          <p className="state-desc">{errorMessage || 'Something went wrong.'}</p>
          <div className="state-actions">
            {!isNotFound && (
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => void fetchProject()}
              >
                Try Again
              </button>
            )}
            <Link to="/projects" className="btn btn-primary">
              Back to Projects
            </Link>
          </div>
        </div>
      ) : (
        <>
          <section className="details-hero-card">
            <div className="details-hero-top">
              <div>
                <div className="details-badges">
                  <span className="project-id-badge">ID #{project.id}</span>
                  {project.projectType && (
                    <span className="meta-chip meta-chip-accent">{project.projectType}</span>
                  )}
                </div>
                <h1 className="details-title">{project.name}</h1>
              </div>

              <div className="details-actions">
                <button
                  type="button"
                  className="btn btn-secondary"
                  onClick={() => setIsEditOpen(true)}
                >
                  <Pencil size={15} aria-hidden="true" />
                  <span>Edit Project</span>
                </button>
                <button
                  type="button"
                  className="btn btn-danger-outline"
                  onClick={() => {
                    setDeleteError(null);
                    setIsDeleteOpen(true);
                  }}
                >
                  <Trash2 size={15} aria-hidden="true" />
                  <span>Delete Project</span>
                </button>
              </div>
            </div>

            <div className="details-description-block">
              <h2 className="section-mini-title">Description</h2>
              <p className={`details-description ${!project.description ? 'is-empty' : ''}`}>
                {project.description || 'No description has been added for this project yet.'}
              </p>
            </div>
          </section>

          <section className="details-meta-grid" aria-label="Project metadata">
            <div className="meta-info-card">
              <span className="meta-info-label">
                <span
                  className="lang-dot"
                  style={{ backgroundColor: getLanguageColor(project.language) }}
                  aria-hidden="true"
                />
                Programming Language
              </span>
              <strong className="meta-info-value">{project.language || 'Not specified'}</strong>
            </div>

            <div className="meta-info-card">
              <span className="meta-info-label">
                <Layers size={14} aria-hidden="true" />
                Framework
              </span>
              <strong className="meta-info-value">{project.framework || 'Not specified'}</strong>
            </div>

            <div className="meta-info-card">
              <span className="meta-info-label">
                <Tag size={14} aria-hidden="true" />
                Project Type
              </span>
              <strong className="meta-info-value">{project.projectType || 'Not specified'}</strong>
            </div>

            <div className="meta-info-card">
              <span className="meta-info-label">
                <Hash size={14} aria-hidden="true" />
                Project ID
              </span>
              <strong className="meta-info-value mono-value">#{project.id}</strong>
            </div>

            <div className="meta-info-card">
              <span className="meta-info-label">
                <Calendar size={14} aria-hidden="true" />
                Created Date
              </span>
              <strong className="meta-info-value">
                {formatProjectDate(project.createdAt, true)}
              </strong>
            </div>

            <div className="meta-info-card">
              <span className="meta-info-label">
                <Clock size={14} aria-hidden="true" />
                Last Updated
              </span>
              <strong className="meta-info-value">
                {formatProjectDate(project.updatedAt, true)}
              </strong>
            </div>
          </section>

          <ProjectFormModal
            isOpen={isEditOpen}
            mode="edit"
            project={project}
            onClose={() => setIsEditOpen(false)}
            onSuccess={handleEditSuccess}
          />

          <DeleteProjectModal
            project={isDeleteOpen ? project : null}
            isDeleting={isDeleting}
            error={deleteError}
            onCancel={() => {
              if (!isDeleting) {
                setIsDeleteOpen(false);
                setDeleteError(null);
              }
            }}
            onConfirm={() => void handleConfirmDelete()}
          />
        </>
      )}
    </div>
  );
}
