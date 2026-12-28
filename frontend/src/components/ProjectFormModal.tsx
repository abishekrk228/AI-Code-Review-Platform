import { AlertCircle, Loader2, X } from 'lucide-react';
import { useEffect, useState, type ChangeEvent, type FormEvent } from 'react';
import { extractApiError, projectService } from '../services/projectService';
import type { Project } from '../types/project';
import {
  EMPTY_PROJECT_FORM,
  PROJECT_FIELD_LIMITS,
  SUGGESTED_FRAMEWORKS,
  SUGGESTED_LANGUAGES,
  SUGGESTED_PROJECT_TYPES,
  toProjectRequest,
  validateProjectForm,
  type ProjectFieldErrors,
  type ProjectFormValues,
} from '../utils/projectValidation';

interface ProjectFormModalProps {
  isOpen: boolean;
  mode: 'create' | 'edit';
  project?: Project | null;
  onClose: () => void;
  onSuccess: (saved: Project) => void;
}

export function ProjectFormModal({
  isOpen,
  mode,
  project,
  onClose,
  onSuccess,
}: ProjectFormModalProps) {
  const [values, setValues] = useState<ProjectFormValues>(EMPTY_PROJECT_FORM);
  const [errors, setErrors] = useState<ProjectFieldErrors>({});
  const [touched, setTouched] = useState<Partial<Record<keyof ProjectFormValues, boolean>>>({});
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  useEffect(() => {
    if (!isOpen) return;

    if (mode === 'edit' && project) {
      setValues({
        name: project.name ?? '',
        description: project.description ?? '',
        language: project.language ?? '',
        framework: project.framework ?? '',
        projectType: project.projectType ?? '',
      });
    } else {
      setValues(EMPTY_PROJECT_FORM);
    }

    setErrors({});
    setTouched({});
    setSubmitError(null);
  }, [isOpen, mode, project]);

  useEffect(() => {
    if (!isOpen) return;

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !isSubmitting) {
        onClose();
      }
    };

    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, isSubmitting, onClose]);

  if (!isOpen) {
    return null;
  }

  const handleChange = (
    event: ChangeEvent<HTMLInputElement | HTMLTextAreaElement>
  ) => {
    const { name, value } = event.target;
    const field = name as keyof ProjectFormValues;
    const nextValues = { ...values, [field]: value };
    setValues(nextValues);
    setSubmitError(null);

    if (touched[field] || errors[field]) {
      const validation = validateProjectForm(nextValues);
      setErrors((prev) => ({ ...prev, [field]: validation[field] }));
    }
  };

  const handleBlur = (field: keyof ProjectFormValues) => {
    setTouched((prev) => ({ ...prev, [field]: true }));
    const validation = validateProjectForm(values);
    setErrors((prev) => ({ ...prev, [field]: validation[field] }));
  };

  const handleSubmit = async (event: FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (isSubmitting) return;

    setSubmitError(null);
    const validationErrors = validateProjectForm(values);
    setErrors(validationErrors);
    setTouched({
      name: true,
      description: true,
      language: true,
      framework: true,
      projectType: true,
    });

    if (Object.keys(validationErrors).length > 0) {
      return;
    }

    setIsSubmitting(true);
    try {
      const payload = toProjectRequest(values);
      const saved =
        mode === 'edit' && project
          ? await projectService.updateProject(project.id, payload)
          : await projectService.createProject(payload);
      onSuccess(saved);
    } catch (error) {
      const parsed = extractApiError(error);
      if (Object.keys(parsed.fieldErrors).length > 0) {
        setErrors((prev) => ({
          ...prev,
          name: parsed.fieldErrors.name ?? prev.name,
          description: parsed.fieldErrors.description ?? prev.description,
          language: parsed.fieldErrors.language ?? prev.language,
          framework: parsed.fieldErrors.framework ?? prev.framework,
          projectType: parsed.fieldErrors.projectType ?? prev.projectType,
        }));
      }
      setSubmitError(parsed.message);
    } finally {
      setIsSubmitting(false);
    }
  };

  const isEdit = mode === 'edit';

  return (
    <div
      className="modal-overlay"
      role="dialog"
      aria-modal="true"
      aria-labelledby="project-modal-title"
      onClick={() => {
        if (!isSubmitting) onClose();
      }}
    >
      <div className="modal-card" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div>
            <h2 id="project-modal-title" className="modal-title">
              {isEdit ? 'Edit Project' : 'Create Project'}
            </h2>
            <p className="modal-subtitle">
              {isEdit
                ? 'Update your project metadata and technical stack.'
                : 'Add a project to organize your AI-powered code reviews.'}
            </p>
          </div>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            disabled={isSubmitting}
            aria-label="Close modal"
          >
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        <form className="modal-form" onSubmit={handleSubmit} noValidate>
          {submitError && (
            <div className="alert alert-error" role="alert">
              <AlertCircle size={18} aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          <div className="field-group">
            <div className="field-label-row">
              <label className="field-label" htmlFor="project-name">
                Project Name <span className="required-mark">*</span>
              </label>
              <span className="char-count">
                {values.name.length}/{PROJECT_FIELD_LIMITS.name}
              </span>
            </div>
            <input
              id="project-name"
              name="name"
              type="text"
              value={values.name}
              onChange={handleChange}
              onBlur={() => handleBlur('name')}
              placeholder="e.g. Payment Gateway API"
              disabled={isSubmitting}
              aria-invalid={Boolean(errors.name)}
              aria-describedby={errors.name ? 'project-name-error' : undefined}
              className={`pm-input ${errors.name ? 'pm-input-error' : ''}`}
              autoFocus
            />
            {errors.name && (
              <p id="project-name-error" className="field-error" role="alert">
                {errors.name}
              </p>
            )}
          </div>

          <div className="field-group">
            <div className="field-label-row">
              <label className="field-label" htmlFor="project-description">
                Description
              </label>
              <span className="char-count">
                {values.description.length}/{PROJECT_FIELD_LIMITS.description}
              </span>
            </div>
            <textarea
              id="project-description"
              name="description"
              rows={4}
              value={values.description}
              onChange={handleChange}
              onBlur={() => handleBlur('description')}
              placeholder="Summarize the repository purpose, architecture, or review goals..."
              disabled={isSubmitting}
              aria-invalid={Boolean(errors.description)}
              aria-describedby={errors.description ? 'project-description-error' : undefined}
              className={`pm-input pm-textarea ${errors.description ? 'pm-input-error' : ''}`}
            />
            {errors.description && (
              <p id="project-description-error" className="field-error" role="alert">
                {errors.description}
              </p>
            )}
          </div>

          <div className="modal-grid-3">
            <div className="field-group">
              <label className="field-label" htmlFor="project-language">
                Language
              </label>
              <input
                id="project-language"
                name="language"
                type="text"
                list="language-suggestions"
                value={values.language}
                onChange={handleChange}
                onBlur={() => handleBlur('language')}
                placeholder="e.g. Java"
                disabled={isSubmitting}
                aria-invalid={Boolean(errors.language)}
                className={`pm-input ${errors.language ? 'pm-input-error' : ''}`}
              />
              <datalist id="language-suggestions">
                {SUGGESTED_LANGUAGES.map((lang) => (
                  <option key={lang} value={lang} />
                ))}
              </datalist>
              {errors.language && (
                <p className="field-error" role="alert">
                  {errors.language}
                </p>
              )}
            </div>

            <div className="field-group">
              <label className="field-label" htmlFor="project-framework">
                Framework
              </label>
              <input
                id="project-framework"
                name="framework"
                type="text"
                list="framework-suggestions"
                value={values.framework}
                onChange={handleChange}
                onBlur={() => handleBlur('framework')}
                placeholder="e.g. Spring Boot"
                disabled={isSubmitting}
                aria-invalid={Boolean(errors.framework)}
                className={`pm-input ${errors.framework ? 'pm-input-error' : ''}`}
              />
              <datalist id="framework-suggestions">
                {SUGGESTED_FRAMEWORKS.map((fw) => (
                  <option key={fw} value={fw} />
                ))}
              </datalist>
              {errors.framework && (
                <p className="field-error" role="alert">
                  {errors.framework}
                </p>
              )}
            </div>

            <div className="field-group">
              <label className="field-label" htmlFor="project-type">
                Project Type
              </label>
              <input
                id="project-type"
                name="projectType"
                type="text"
                list="project-type-suggestions"
                value={values.projectType}
                onChange={handleChange}
                onBlur={() => handleBlur('projectType')}
                placeholder="e.g. Web"
                disabled={isSubmitting}
                aria-invalid={Boolean(errors.projectType)}
                className={`pm-input ${errors.projectType ? 'pm-input-error' : ''}`}
              />
              <datalist id="project-type-suggestions">
                {SUGGESTED_PROJECT_TYPES.map((type) => (
                  <option key={type} value={type} />
                ))}
              </datalist>
              {errors.projectType && (
                <p className="field-error" role="alert">
                  {errors.projectType}
                </p>
              )}
            </div>
          </div>

          <div className="modal-actions">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={onClose}
              disabled={isSubmitting}
            >
              Cancel
            </button>
            <button type="submit" className="btn btn-primary" disabled={isSubmitting}>
              {isSubmitting ? (
                <>
                  <Loader2 className="spinner" size={16} aria-hidden="true" />
                  <span>{isEdit ? 'Saving...' : 'Creating...'}</span>
                </>
              ) : (
                <span>{isEdit ? 'Save Changes' : 'Create Project'}</span>
              )}
            </button>
          </div>
        </form>
      </div>
    </div>
  );
}
