import {
  Filter,
  FolderKanban,
  FolderPlus,
  LayoutGrid,
  List,
  Loader2,
  Plus,
  RefreshCw,
  Search,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { DeleteProjectModal } from '../components/DeleteProjectModal';
import { NotificationBanner } from '../components/NotificationBanner';
import { ProjectCard } from '../components/ProjectCard';
import { ProjectFormModal } from '../components/ProjectFormModal';
import { ProjectsTable } from '../components/ProjectsTable';
import { extractApiError, projectService } from '../services/projectService';
import type { Project } from '../types/project';
import { SUGGESTED_LANGUAGES, SUGGESTED_PROJECT_TYPES } from '../utils/projectValidation';

interface LocationState {
  notice?: {
    type: 'success' | 'error';
    message: string;
  };
}

export function ProjectsPage() {
  const location = useLocation();
  const navigate = useNavigate();

  const [allProjects, setAllProjects] = useState<Project[]>([]);
  const [displayedProjects, setDisplayedProjects] = useState<Project[]>([]);
  const [isLoading, setIsLoading] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [fetchError, setFetchError] = useState<string | null>(null);

  const [searchInput, setSearchInput] = useState('');
  const [debouncedSearch, setDebouncedSearch] = useState('');
  const [languageFilter, setLanguageFilter] = useState('');
  const [typeFilter, setTypeFilter] = useState('');
  const [viewMode, setViewMode] = useState<'grid' | 'table'>('grid');

  const [notice, setNotice] = useState<{ type: 'success' | 'error'; message: string } | null>(null);
  const [formState, setFormState] = useState<{
    isOpen: boolean;
    mode: 'create' | 'edit';
    project: Project | null;
  }>({ isOpen: false, mode: 'create', project: null });

  const [projectToDelete, setProjectToDelete] = useState<Project | null>(null);
  const [isDeleting, setIsDeleting] = useState(false);
  const [deleteError, setDeleteError] = useState<string | null>(null);

  const requestSeqRef = useRef(0);
  const hasLoadedOnceRef = useRef(false);

  // Read transient notice passed from other pages (e.g., after delete on details page)
  useEffect(() => {
    const state = location.state as LocationState | null;
    if (state?.notice) {
      setNotice(state.notice);
      navigate(location.pathname, { replace: true, state: null });
    }
  }, [location.pathname, location.state, navigate]);

  // Debounce search input to avoid spamming the backend on every keystroke
  useEffect(() => {
    const trimmed = searchInput.trim();
    if (!trimmed) {
      setDebouncedSearch('');
      return;
    }

    const timer = window.setTimeout(() => {
      setDebouncedSearch(trimmed);
    }, 300);

    return () => window.clearTimeout(timer);
  }, [searchInput]);

  const loadProjects = useCallback(
    async (options?: { refreshAllOnly?: boolean }) => {
      const seq = ++requestSeqRef.current;
      const hasSearch = debouncedSearch.length > 0;
      const hasFilters = Boolean(languageFilter || typeFilter);

      if (!hasLoadedOnceRef.current) {
        setIsLoading(true);
      } else {
        setIsRefreshing(true);
      }
      setFetchError(null);

      try {
        if (options?.refreshAllOnly || (!hasSearch && !hasFilters)) {
          const all = await projectService.getAllProjects();
          if (seq !== requestSeqRef.current) return;
          setAllProjects(all);

          if (!hasSearch && !hasFilters) {
            setDisplayedProjects(all);
            hasLoadedOnceRef.current = true;
            return;
          }
        }

        let results: Project[];
        if (hasFilters) {
          const filtered = await projectService.filterProjects({
            language: languageFilter || undefined,
            projectType: typeFilter || undefined,
          });
          results = hasSearch
            ? filtered.filter((p) =>
                p.name.toLowerCase().includes(debouncedSearch.toLowerCase())
              )
            : filtered;
        } else {
          results = await projectService.searchProjects(debouncedSearch);
        }

        if (seq !== requestSeqRef.current) return;
        setDisplayedProjects(results);
        hasLoadedOnceRef.current = true;
      } catch (error) {
        if (seq !== requestSeqRef.current) return;
        setFetchError(extractApiError(error).message);
      } finally {
        if (seq === requestSeqRef.current) {
          setIsLoading(false);
          setIsRefreshing(false);
        }
      }
    },
    [debouncedSearch, languageFilter, typeFilter]
  );

  useEffect(() => {
    void loadProjects();
  }, [loadProjects]);

  const availableLanguages = useMemo(() => {
    const map = new Map<string, string>();
    allProjects.forEach((p) => {
      const lang = p.language?.trim();
      if (lang) map.set(lang.toLowerCase(), lang);
    });
    SUGGESTED_LANGUAGES.forEach((lang) => {
      if (!map.has(lang.toLowerCase())) map.set(lang.toLowerCase(), lang);
    });
    return Array.from(map.values()).sort((a, b) => a.localeCompare(b));
  }, [allProjects]);

  const availableTypes = useMemo(() => {
    const map = new Map<string, string>();
    allProjects.forEach((p) => {
      const type = p.projectType?.trim();
      if (type) map.set(type.toLowerCase(), type);
    });
    SUGGESTED_PROJECT_TYPES.forEach((type) => {
      if (!map.has(type.toLowerCase())) map.set(type.toLowerCase(), type);
    });
    return Array.from(map.values()).sort((a, b) => a.localeCompare(b));
  }, [allProjects]);

  const uniqueLanguagesCount = useMemo(() => {
    const set = new Set<string>();
    allProjects.forEach((p) => {
      if (p.language?.trim()) set.add(p.language.trim().toLowerCase());
    });
    return set.size;
  }, [allProjects]);

  const uniqueTypesCount = useMemo(() => {
    const set = new Set<string>();
    allProjects.forEach((p) => {
      if (p.projectType?.trim()) set.add(p.projectType.trim().toLowerCase());
    });
    return set.size;
  }, [allProjects]);

  const hasActiveQuery = Boolean(searchInput.trim() || languageFilter || typeFilter);

  const handleClearFilters = () => {
    setSearchInput('');
    setDebouncedSearch('');
    setLanguageFilter('');
    setTypeFilter('');
  };

  const handleOpenCreate = () => {
    setFormState({ isOpen: true, mode: 'create', project: null });
  };

  const handleOpenEdit = (project: Project) => {
    setFormState({ isOpen: true, mode: 'edit', project });
  };

  const handleFormSuccess = (saved: Project) => {
    const wasEdit = formState.mode === 'edit';
    setFormState({ isOpen: false, mode: 'create', project: null });
    setNotice({
      type: 'success',
      message: wasEdit
        ? `Project "${saved.name}" updated successfully.`
        : `Project "${saved.name}" created successfully.`,
    });
    void loadProjects({ refreshAllOnly: true });
  };

  const handleRequestDelete = (project: Project) => {
    setDeleteError(null);
    setProjectToDelete(project);
  };

  const handleConfirmDelete = async () => {
    if (!projectToDelete || isDeleting) return;
    setIsDeleting(true);
    setDeleteError(null);

    try {
      const target = projectToDelete;
      await projectService.deleteProject(target.id);
      setAllProjects((prev) => prev.filter((p) => p.id !== target.id));
      setDisplayedProjects((prev) => prev.filter((p) => p.id !== target.id));
      setProjectToDelete(null);
      setNotice({
        type: 'success',
        message: `Project "${target.name}" was deleted.`,
      });
    } catch (error) {
      setDeleteError(extractApiError(error).message);
    } finally {
      setIsDeleting(false);
    }
  };

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <div className="page-title-row">
            <h1 className="page-title">Projects</h1>
            <span className="count-badge">
              {allProjects.length} {allProjects.length === 1 ? 'project' : 'projects'}
            </span>
          </div>
          <p className="page-subtitle">
            Manage your repositories and configure targets for AI-powered code reviews.
          </p>
        </div>

        <button type="button" className="btn btn-primary" onClick={handleOpenCreate}>
          <Plus size={18} aria-hidden="true" />
          <span>Create Project</span>
        </button>
      </div>

      {notice && (
        <NotificationBanner
          type={notice.type}
          message={notice.message}
          onDismiss={() => setNotice(null)}
        />
      )}

      <section className="stats-strip" aria-label="Project summary">
        <div className="stat-card">
          <span className="stat-label">Total Projects</span>
          <strong className="stat-value">{allProjects.length}</strong>
        </div>
        <div className="stat-card">
          <span className="stat-label">Languages Used</span>
          <strong className="stat-value">{uniqueLanguagesCount}</strong>
        </div>
        <div className="stat-card">
          <span className="stat-label">Project Types</span>
          <strong className="stat-value">{uniqueTypesCount}</strong>
        </div>
      </section>

      <section className="toolbar-card" aria-label="Search and filter projects">
        <div className="search-field">
          <Search className="search-icon" size={16} aria-hidden="true" />
          <input
            type="search"
            value={searchInput}
            onChange={(e) => setSearchInput(e.target.value)}
            placeholder="Search projects by name..."
            aria-label="Search projects by name"
            className="toolbar-search-input"
          />
          {searchInput && (
            <button
              type="button"
              className="search-clear-btn"
              onClick={() => {
                setSearchInput('');
                setDebouncedSearch('');
              }}
              aria-label="Clear search"
            >
              <X size={15} aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="filter-controls">
          <div className="select-wrapper">
            <Filter className="select-icon" size={14} aria-hidden="true" />
            <select
              value={languageFilter}
              onChange={(e) => setLanguageFilter(e.target.value)}
              aria-label="Filter by programming language"
              className="toolbar-select"
            >
              <option value="">All languages</option>
              {availableLanguages.map((lang) => (
                <option key={lang} value={lang}>
                  {lang}
                </option>
              ))}
            </select>
          </div>

          <select
            value={typeFilter}
            onChange={(e) => setTypeFilter(e.target.value)}
            aria-label="Filter by project type"
            className="toolbar-select"
          >
            <option value="">All types</option>
            {availableTypes.map((type) => (
              <option key={type} value={type}>
                {type}
              </option>
            ))}
          </select>

          {hasActiveQuery && (
            <button
              type="button"
              className="btn btn-ghost"
              onClick={handleClearFilters}
            >
              <X size={14} aria-hidden="true" />
              <span>Clear</span>
            </button>
          )}

          <div className="view-toggle" role="group" aria-label="View mode">
            <button
              type="button"
              className={`view-toggle-btn ${viewMode === 'grid' ? 'active' : ''}`}
              onClick={() => setViewMode('grid')}
              aria-label="Card view"
              aria-pressed={viewMode === 'grid'}
            >
              <LayoutGrid size={16} aria-hidden="true" />
            </button>
            <button
              type="button"
              className={`view-toggle-btn ${viewMode === 'table' ? 'active' : ''}`}
              onClick={() => setViewMode('table')}
              aria-label="Table view"
              aria-pressed={viewMode === 'table'}
            >
              <List size={16} aria-hidden="true" />
            </button>
          </div>
        </div>
      </section>

      {isRefreshing && !isLoading && (
        <div className="inline-loading-bar" role="status" aria-live="polite">
          <Loader2 className="spinner" size={14} aria-hidden="true" />
          <span>Updating projects...</span>
        </div>
      )}

      {isLoading ? (
        <div className="state-card" role="status" aria-live="polite">
          <Loader2 className="spinner state-spinner" size={28} aria-hidden="true" />
          <p className="state-title">Loading your projects...</p>
        </div>
      ) : fetchError ? (
        <div className="state-card state-error" role="alert">
          <p className="state-title">Unable to load projects</p>
          <p className="state-desc">{fetchError}</p>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => void loadProjects({ refreshAllOnly: true })}
          >
            <RefreshCw size={15} aria-hidden="true" />
            <span>Try Again</span>
          </button>
        </div>
      ) : displayedProjects.length === 0 ? (
        hasActiveQuery ? (
          <div className="state-card">
            <span className="empty-icon-circle" aria-hidden="true">
              <Search size={24} />
            </span>
            <h2 className="state-title">No matching projects</h2>
            <p className="state-desc">
              No projects match your current search or filter criteria.
            </p>
            <button type="button" className="btn btn-secondary" onClick={handleClearFilters}>
              Clear Search &amp; Filters
            </button>
          </div>
        ) : (
          <div className="state-card">
            <span className="empty-icon-circle" aria-hidden="true">
              <FolderKanban size={26} />
            </span>
            <h2 className="state-title">No projects yet</h2>
            <p className="state-desc">
              Create your first project to track its tech stack and prepare for AI-powered code reviews.
            </p>
            <button type="button" className="btn btn-primary" onClick={handleOpenCreate}>
              <FolderPlus size={17} aria-hidden="true" />
              <span>Create Your First Project</span>
            </button>
          </div>
        )
      ) : viewMode === 'grid' ? (
        <>
          {hasActiveQuery && (
            <p className="results-summary">
              Showing <strong>{displayedProjects.length}</strong> of{' '}
              <strong>{allProjects.length}</strong> projects
            </p>
          )}
          <section className="projects-grid" aria-label="Projects list">
            {displayedProjects.map((project) => (
              <ProjectCard
                key={project.id}
                project={project}
                onEdit={handleOpenEdit}
                onDelete={handleRequestDelete}
              />
            ))}
          </section>
        </>
      ) : (
        <>
          {hasActiveQuery && (
            <p className="results-summary">
              Showing <strong>{displayedProjects.length}</strong> of{' '}
              <strong>{allProjects.length}</strong> projects
            </p>
          )}
          <ProjectsTable
            projects={displayedProjects}
            onEdit={handleOpenEdit}
            onDelete={handleRequestDelete}
          />
        </>
      )}

      <ProjectFormModal
        isOpen={formState.isOpen}
        mode={formState.mode}
        project={formState.project}
        onClose={() => setFormState({ isOpen: false, mode: 'create', project: null })}
        onSuccess={handleFormSuccess}
      />

      <DeleteProjectModal
        project={projectToDelete}
        isDeleting={isDeleting}
        error={deleteError}
        onCancel={() => {
          if (!isDeleting) {
            setProjectToDelete(null);
            setDeleteError(null);
          }
        }}
        onConfirm={() => void handleConfirmDelete()}
      />
    </div>
  );
}
