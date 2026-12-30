import {
  AlertCircle,
  Check,
  ChevronLeft,
  ChevronRight,
  GitBranch,
  Globe,
  Link2,
  Loader2,
  Lock,
  Search,
  X,
} from 'lucide-react';
import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link } from 'react-router-dom';
import { extractApiError, githubService } from '../services/githubService';
import type {
  GitHubInstallationResponse,
  GitHubRepoPageResponse,
  GitHubRepoSummary,
  LinkedRepositoryResponse,
} from '../types/github';
import { getLanguageColor } from '../utils/projectValidation';

const DEFAULT_PER_PAGE = 30;

interface LinkRepositoryModalProps {
  isOpen: boolean;
  projectId: number;
  currentGithubRepoId?: number | null;
  onClose: () => void;
  onLinked: (linked: LinkedRepositoryResponse) => void;
}

export function LinkRepositoryModal({
  isOpen,
  projectId,
  currentGithubRepoId = null,
  onClose,
  onLinked,
}: LinkRepositoryModalProps) {
  const [installations, setInstallations] = useState<GitHubInstallationResponse[]>([]);
  const [selectedInstallationId, setSelectedInstallationId] = useState<number | null>(null);
  const [isLoadingInstallations, setIsLoadingInstallations] = useState(false);
  const [installationsError, setInstallationsError] = useState<string | null>(null);

  const [repoPage, setRepoPage] = useState<GitHubRepoPageResponse | null>(null);
  const [page, setPage] = useState(1);
  const [isLoadingRepos, setIsLoadingRepos] = useState(false);
  const [reposError, setReposError] = useState<string | null>(null);

  const [filterText, setFilterText] = useState('');
  const [selectedRepoId, setSelectedRepoId] = useState<number | null>(null);
  const [submitError, setSubmitError] = useState<string | null>(null);
  const [isSubmitting, setIsSubmitting] = useState(false);

  const repoSeqRef = useRef(0);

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

  const loadInstallations = useCallback(async () => {
    setIsLoadingInstallations(true);
    setInstallationsError(null);
    try {
      const data = await githubService.listInstallations();
      setInstallations(data);
      if (data.length > 0) {
        setSelectedInstallationId(data[0].installationId);
      } else {
        setSelectedInstallationId(null);
      }
    } catch (err) {
      setInstallationsError(extractApiError(err).message);
    } finally {
      setIsLoadingInstallations(false);
    }
  }, []);

  useEffect(() => {
    if (!isOpen) return;
    setRepoPage(null);
    setPage(1);
    setFilterText('');
    setSelectedRepoId(currentGithubRepoId);
    setSubmitError(null);
    setReposError(null);
    void loadInstallations();
  }, [isOpen, currentGithubRepoId, loadInstallations]);

  const loadRepos = useCallback(
    async (installationId: number, targetPage: number) => {
      const seq = ++repoSeqRef.current;
      setIsLoadingRepos(true);
      setReposError(null);
      try {
        const data = await githubService.listInstallationRepositories(
          installationId,
          targetPage,
          DEFAULT_PER_PAGE
        );
        if (seq !== repoSeqRef.current) return;
        setRepoPage(data);
      } catch (err) {
        if (seq !== repoSeqRef.current) return;
        setRepoPage(null);
        setReposError(extractApiError(err).message);
      } finally {
        if (seq === repoSeqRef.current) {
          setIsLoadingRepos(false);
        }
      }
    },
    []
  );

  useEffect(() => {
    if (!isOpen || selectedInstallationId === null) return;
    void loadRepos(selectedInstallationId, page);
  }, [isOpen, selectedInstallationId, page, loadRepos]);

  const filteredRepos = useMemo<GitHubRepoSummary[]>(() => {
    const items = repoPage?.repositories ?? [];
    const query = filterText.trim().toLowerCase();
    if (!query) return items;

    return items.filter(
      (repo) =>
        repo.name.toLowerCase().includes(query) ||
        repo.fullName.toLowerCase().includes(query) ||
        (repo.description ?? '').toLowerCase().includes(query) ||
        (repo.language ?? '').toLowerCase().includes(query)
    );
  }, [repoPage, filterText]);

  if (!isOpen) {
    return null;
  }

  const totalCount = repoPage?.totalCount ?? 0;
  const perPage = repoPage?.perPage ?? DEFAULT_PER_PAGE;
  const totalPages = Math.max(1, Math.ceil(totalCount / perPage));
  const canGoPrev = page > 1 && !isLoadingRepos;
  const canGoNext = page < totalPages && !isLoadingRepos;

  const handleInstallationChange = (nextId: number) => {
    if (nextId === selectedInstallationId) return;
    setSelectedInstallationId(nextId);
    setPage(1);
    setFilterText('');
    setSelectedRepoId(null);
    setSubmitError(null);
  };

  const handleLinkSubmit = async () => {
    if (isSubmitting || selectedInstallationId === null || selectedRepoId === null) return;
    setIsSubmitting(true);
    setSubmitError(null);

    try {
      const linked = await githubService.linkRepository(projectId, {
        installationId: selectedInstallationId,
        githubRepoId: selectedRepoId,
      });
      onLinked(linked);
    } catch (err) {
      setSubmitError(extractApiError(err).message);
    } finally {
      setIsSubmitting(false);
    }
  };

  return (
    <div
      className="modal-overlay"
      role="dialog"
      aria-modal="true"
      aria-labelledby="link-repo-modal-title"
      onClick={() => {
        if (!isSubmitting) onClose();
      }}
    >
      <div className="modal-card modal-card-lg" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div>
            <h2 id="link-repo-modal-title" className="modal-title">
              Link GitHub Repository
            </h2>
            <p className="modal-subtitle">
              Choose an installation and select a repository to link to this project.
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

        <div className="modal-form">
          {submitError && (
            <div className="alert alert-error" role="alert">
              <AlertCircle size={18} aria-hidden="true" />
              <span>{submitError}</span>
            </div>
          )}

          {isLoadingInstallations ? (
            <div className="state-card state-card-compact" role="status">
              <Loader2 className="spinner state-spinner" size={20} aria-hidden="true" />
              <span>Loading GitHub installations...</span>
            </div>
          ) : installationsError ? (
            <div className="state-card state-card-compact state-error" role="alert">
              <span>{installationsError}</span>
              <button
                type="button"
                className="btn btn-secondary"
                onClick={() => void loadInstallations()}
              >
                Retry
              </button>
            </div>
          ) : installations.length === 0 ? (
            <div className="state-card">
              <p className="state-title">No GitHub installations connected</p>
              <p className="state-desc">
                Connect your GitHub App first to browse and link repositories.
              </p>
              <Link to="/integrations/github" className="btn btn-primary" onClick={onClose}>
                Go to GitHub Integrations
              </Link>
            </div>
          ) : (
            <>
              <div className="link-modal-controls">
                <div className="field-group">
                  <label className="field-label" htmlFor="gh-installation-select">
                    GitHub Installation
                  </label>
                  <select
                    id="gh-installation-select"
                    value={selectedInstallationId ?? ''}
                    onChange={(e) => handleInstallationChange(Number(e.target.value))}
                    disabled={isSubmitting}
                    className="toolbar-select"
                  >
                    {installations.map((inst) => (
                      <option key={inst.installationId} value={inst.installationId}>
                        {inst.accountLogin} (#{inst.installationId})
                      </option>
                    ))}
                  </select>
                </div>

                <div className="field-group">
                  <label className="field-label" htmlFor="gh-repo-filter">
                    Filter current page
                  </label>
                  <div className="search-field">
                    <Search className="search-icon" size={15} aria-hidden="true" />
                    <input
                      id="gh-repo-filter"
                      type="search"
                      value={filterText}
                      onChange={(e) => setFilterText(e.target.value)}
                      placeholder="Filter loaded repositories..."
                      disabled={isSubmitting || isLoadingRepos}
                      className="toolbar-search-input"
                    />
                  </div>
                </div>
              </div>

              {isLoadingRepos ? (
                <div className="state-card state-card-compact" role="status">
                  <Loader2 className="spinner state-spinner" size={20} aria-hidden="true" />
                  <span>Loading repositories...</span>
                </div>
              ) : reposError ? (
                <div className="state-card state-card-compact state-error" role="alert">
                  <span>{reposError}</span>
                  {selectedInstallationId !== null && (
                    <button
                      type="button"
                      className="btn btn-secondary"
                      onClick={() => void loadRepos(selectedInstallationId, page)}
                    >
                      Retry
                    </button>
                  )}
                </div>
              ) : filteredRepos.length === 0 ? (
                <div className="state-card state-card-compact">
                  <span>
                    {filterText.trim()
                      ? 'No repositories on this page match your filter.'
                      : 'No repositories are accessible under this installation.'}
                  </span>
                </div>
              ) : (
                <div className="repo-select-list" role="radiogroup" aria-label="Repositories">
                  {filteredRepos.map((repo) => {
                    const isSelected = selectedRepoId === repo.githubRepoId;
                    return (
                      <button
                        key={repo.githubRepoId}
                        type="button"
                        role="radio"
                        aria-checked={isSelected}
                        disabled={isSubmitting}
                        className={`repo-select-item ${isSelected ? 'is-selected' : ''}`}
                        onClick={() => {
                          setSelectedRepoId(repo.githubRepoId);
                          setSubmitError(null);
                        }}
                      >
                        <div className="repo-select-main">
                          <div className="repo-select-title-row">
                            <span className="repo-select-name">{repo.fullName}</span>
                            <span className="meta-chip">
                              {repo.isPrivate ? (
                                <>
                                  <Lock size={11} aria-hidden="true" /> Private
                                </>
                              ) : (
                                <>
                                  <Globe size={11} aria-hidden="true" /> Public
                                </>
                              )}
                            </span>
                          </div>
                          {repo.description && (
                            <p className="repo-select-desc">{repo.description}</p>
                          )}
                          <div className="repo-select-meta">
                            {repo.language && (
                              <span className="meta-chip">
                                <span
                                  className="lang-dot"
                                  style={{ backgroundColor: getLanguageColor(repo.language) }}
                                  aria-hidden="true"
                                />
                                {repo.language}
                              </span>
                            )}
                            {repo.defaultBranch && (
                              <span className="meta-chip">
                                <GitBranch size={11} aria-hidden="true" />
                                {repo.defaultBranch}
                              </span>
                            )}
                          </div>
                        </div>

                        <span className={`repo-radio-indicator ${isSelected ? 'checked' : ''}`}>
                          {isSelected && <Check size={13} aria-hidden="true" />}
                        </span>
                      </button>
                    );
                  })}
                </div>
              )}

              {repoPage && totalCount > 0 && (
                <div className="pagination-bar">
                  <span className="pagination-info">
                    Page <strong>{page}</strong> of <strong>{totalPages}</strong> ({totalCount}{' '}
                    total)
                  </span>
                  <div className="pagination-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={!canGoPrev || isSubmitting}
                      onClick={() => setPage((p) => Math.max(1, p - 1))}
                    >
                      <ChevronLeft size={15} aria-hidden="true" />
                      <span>Previous</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={!canGoNext || isSubmitting}
                      onClick={() => setPage((p) => p + 1)}
                    >
                      <span>Next</span>
                      <ChevronRight size={15} aria-hidden="true" />
                    </button>
                  </div>
                </div>
              )}
            </>
          )}

          <div className="modal-actions">
            <button
              type="button"
              className="btn btn-secondary"
              onClick={onClose}
              disabled={isSubmitting}
            >
              Cancel
            </button>
            {installations.length > 0 && (
              <button
                type="button"
                className="btn btn-primary"
                onClick={() => void handleLinkSubmit()}
                disabled={isSubmitting || selectedInstallationId === null || selectedRepoId === null}
              >
                {isSubmitting ? (
                  <>
                    <Loader2 className="spinner" size={16} aria-hidden="true" />
                    <span>Linking...</span>
                  </>
                ) : (
                  <>
                    <Link2 size={16} aria-hidden="true" />
                    <span>Link Repository</span>
                  </>
                )}
              </button>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
