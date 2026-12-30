import {
  ExternalLink,
  FolderGit2,
  GitBranch,
  Globe,
  Loader2,
  Lock,
  Plus,
  RefreshCw,
  ChevronLeft,
  ChevronRight,
  Unplug,
  UserCheck,
  Calendar,
} from 'lucide-react';
import { useCallback, useEffect, useRef, useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { DisconnectInstallationModal } from '../components/DisconnectInstallationModal';
import { NotificationBanner } from '../components/NotificationBanner';
import { extractApiError, githubService } from '../services/githubService';
import type {
  GitHubInstallationResponse,
  GitHubRepoPageResponse,
} from '../types/github';
import { formatProjectDate, getLanguageColor } from '../utils/projectValidation';

const DEFAULT_PER_PAGE = 30;

interface LocationState {
  notice?: {
    type: 'success' | 'error';
    message: string;
  };
}

export function GitHubIntegrationPage() {
  const location = useLocation();
  const navigate = useNavigate();

  const [installations, setInstallations] = useState<GitHubInstallationResponse[]>([]);
  const [isLoadingInstallations, setIsLoadingInstallations] = useState(true);
  const [installationsError, setInstallationsError] = useState<string | null>(null);

  const [isConnecting, setIsConnecting] = useState(false);
  const [notice, setNotice] = useState<{ type: 'success' | 'error'; message: string } | null>(null);

  const [selectedInstallation, setSelectedInstallation] =
    useState<GitHubInstallationResponse | null>(null);
  const [repoPage, setRepoPage] = useState<GitHubRepoPageResponse | null>(null);
  const [page, setPage] = useState(1);
  const [isLoadingRepos, setIsLoadingRepos] = useState(false);
  const [reposError, setReposError] = useState<string | null>(null);

  const [installationToDisconnect, setInstallationToDisconnect] =
    useState<GitHubInstallationResponse | null>(null);

  const repoSeqRef = useRef(0);

  // Consume transient callback notice so refreshing does not replay it
  useEffect(() => {
    const state = location.state as LocationState | null;
    if (state?.notice) {
      setNotice(state.notice);
      navigate(location.pathname, { replace: true, state: null });
    }
  }, [location.pathname, location.state, navigate]);

  const loadInstallations = useCallback(async () => {
    setIsLoadingInstallations(true);
    setInstallationsError(null);
    try {
      const data = await githubService.listInstallations();
      setInstallations(data);
    } catch (err) {
      setInstallationsError(extractApiError(err).message);
    } finally {
      setIsLoadingInstallations(false);
    }
  }, []);

  useEffect(() => {
    void loadInstallations();
  }, [loadInstallations]);

  const loadRepositories = useCallback(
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
    if (!selectedInstallation) return;
    void loadRepositories(selectedInstallation.installationId, page);
  }, [selectedInstallation, page, loadRepositories]);

  const handleConnectGitHub = async () => {
    if (isConnecting) return;
    setIsConnecting(true);
    setNotice(null);

    try {
      const response = await githubService.getInstallUrl();
      if (!response.installUrl || !response.installUrl.startsWith('https://github.com/')) {
        setNotice({
          type: 'error',
          message: 'Received an invalid GitHub installation URL from the server.',
        });
        setIsConnecting(false);
        return;
      }
      window.location.assign(response.installUrl);
    } catch (err) {
      setNotice({
        type: 'error',
        message: extractApiError(err).message,
      });
      setIsConnecting(false);
    }
  };

  const handleBrowseRepositories = (installation: GitHubInstallationResponse) => {
    if (selectedInstallation?.installationId === installation.installationId) {
      void loadRepositories(installation.installationId, page);
      return;
    }
    setRepoPage(null);
    setReposError(null);
    setPage(1);
    setSelectedInstallation(installation);
  };

  const handleDisconnected = (removed: GitHubInstallationResponse) => {
    setInstallationToDisconnect(null);
    if (selectedInstallation?.installationId === removed.installationId) {
      setSelectedInstallation(null);
      setRepoPage(null);
      setReposError(null);
      setPage(1);
    }
    setNotice({
      type: 'success',
      message: `Disconnected GitHub installation for "${removed.accountLogin}".`,
    });
    void loadInstallations();
  };

  const totalCount = repoPage?.totalCount ?? 0;
  const perPage = repoPage?.perPage ?? DEFAULT_PER_PAGE;
  const totalPages = Math.max(1, Math.ceil(totalCount / perPage));
  const canGoPrev = page > 1 && !isLoadingRepos;
  const canGoNext = page < totalPages && !isLoadingRepos;

  return (
    <div className="page-container">
      <div className="page-header">
        <div>
          <div className="page-title-row">
            <h1 className="page-title">GitHub Integrations</h1>
            <span className="count-badge">
              {installations.length}{' '}
              {installations.length === 1 ? 'installation' : 'installations'}
            </span>
          </div>
          <p className="page-subtitle">
            Connect your GitHub App installations and browse repositories available for linking.
          </p>
        </div>

        <button
          type="button"
          className="btn btn-primary"
          onClick={() => void handleConnectGitHub()}
          disabled={isConnecting}
        >
          {isConnecting ? (
            <>
              <Loader2 className="spinner" size={17} aria-hidden="true" />
              <span>Redirecting...</span>
            </>
          ) : (
            <>
              <Plus size={18} aria-hidden="true" />
              <span>Connect GitHub App</span>
            </>
          )}
        </button>
      </div>

      {notice && (
        <NotificationBanner
          type={notice.type}
          message={notice.message}
          onDismiss={() => setNotice(null)}
        />
      )}

      {isLoadingInstallations ? (
        <div className="state-card" role="status" aria-live="polite">
          <Loader2 className="spinner state-spinner" size={28} aria-hidden="true" />
          <p className="state-title">Loading GitHub installations...</p>
        </div>
      ) : installationsError ? (
        <div className="state-card state-error" role="alert">
          <p className="state-title">Unable to load GitHub installations</p>
          <p className="state-desc">{installationsError}</p>
          <button
            type="button"
            className="btn btn-secondary"
            onClick={() => void loadInstallations()}
          >
            <RefreshCw size={15} aria-hidden="true" />
            <span>Try Again</span>
          </button>
        </div>
      ) : installations.length === 0 ? (
        <div className="state-card">
          <span className="empty-icon-circle" aria-hidden="true">
            <FolderGit2 size={26} />
          </span>
          <h2 className="state-title">No GitHub installations connected</h2>
          <p className="state-desc">
            Install the CodeReview AI GitHub App to browse your repositories and link them to
            projects.
          </p>
          <button
            type="button"
            className="btn btn-primary"
            onClick={() => void handleConnectGitHub()}
            disabled={isConnecting}
          >
            <Plus size={17} aria-hidden="true" />
            <span>Connect GitHub App</span>
          </button>
        </div>
      ) : (
        <section className="installations-grid" aria-label="Connected GitHub installations">
          {installations.map((inst) => {
            const isSelected = selectedInstallation?.installationId === inst.installationId;
            return (
              <article
                key={inst.installationId}
                className={`installation-card ${isSelected ? 'is-selected' : ''}`}
              >
                <div className="installation-card-top">
                  <div className="installation-identity">
                    <span className="installation-icon" aria-hidden="true">
                      <UserCheck size={18} />
                    </span>
                    <div>
                      <h2 className="installation-login">{inst.accountLogin}</h2>
                      <span className="project-id-badge">ID #{inst.installationId}</span>
                    </div>
                  </div>
                </div>

                <div className="project-meta-chips">
                  {inst.accountType && <span className="meta-chip">{inst.accountType}</span>}
                  {inst.repositorySelection && (
                    <span className="meta-chip meta-chip-accent">
                      Repos: {inst.repositorySelection}
                    </span>
                  )}
                </div>

                <span className="project-date">
                  <Calendar size={13} aria-hidden="true" />
                  Connected {formatProjectDate(inst.createdAt)}
                </span>

                <div className="installation-card-actions">
                  <button
                    type="button"
                    className={`btn btn-sm ${isSelected ? 'btn-primary' : 'btn-secondary'}`}
                    onClick={() => handleBrowseRepositories(inst)}
                  >
                    <FolderGit2 size={14} aria-hidden="true" />
                    <span>Browse Repositories</span>
                  </button>
                  <button
                    type="button"
                    className="btn btn-sm btn-danger-outline"
                    onClick={() => setInstallationToDisconnect(inst)}
                  >
                    <Unplug size={14} aria-hidden="true" />
                    <span>Disconnect</span>
                  </button>
                </div>
              </article>
            );
          })}
        </section>
      )}

      {selectedInstallation && (
        <section className="repos-panel" aria-label="Installation repositories">
          <div className="repos-panel-header">
            <div>
              <h2 className="section-heading">
                Repositories for {selectedInstallation.accountLogin}
              </h2>
              <p className="section-subheading">
                Installation #{selectedInstallation.installationId}
                {repoPage ? ` • ${totalCount} accessible` : ''}
              </p>
            </div>
            <button
              type="button"
              className="btn btn-secondary btn-sm"
              onClick={() => void loadRepositories(selectedInstallation.installationId, page)}
              disabled={isLoadingRepos}
            >
              <RefreshCw size={14} className={isLoadingRepos ? 'spinner' : ''} aria-hidden="true" />
              <span>Refresh</span>
            </button>
          </div>

          {isLoadingRepos ? (
            <div className="state-card state-card-compact" role="status">
              <Loader2 className="spinner state-spinner" size={20} aria-hidden="true" />
              <span>Loading repositories...</span>
            </div>
          ) : reposError ? (
            <div className="state-card state-card-compact state-error" role="alert">
              <span>{reposError}</span>
              <button
                type="button"
                className="btn btn-secondary btn-sm"
                onClick={() => void loadRepositories(selectedInstallation.installationId, page)}
              >
                Try Again
              </button>
            </div>
          ) : !repoPage || repoPage.repositories.length === 0 ? (
            <div className="state-card state-card-compact">
              <span>No repositories are currently accessible under this installation.</span>
            </div>
          ) : (
            <>
              <div className="repo-browse-list">
                {repoPage.repositories.map((repo) => (
                  <article key={repo.githubRepoId} className="repo-browse-item">
                    <div className="repo-select-main">
                      <div className="repo-select-title-row">
                        <strong className="repo-select-name">{repo.fullName}</strong>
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
                      <p className={`repo-select-desc ${!repo.description ? 'is-empty' : ''}`}>
                        {repo.description || 'No description provided.'}
                      </p>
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

                    <a
                      href={repo.htmlUrl}
                      target="_blank"
                      rel="noopener noreferrer"
                      className="btn btn-secondary btn-sm"
                    >
                      <span>Open on GitHub</span>
                      <ExternalLink size={13} aria-hidden="true" />
                    </a>
                  </article>
                ))}
              </div>

              {totalCount > 0 && (
                <div className="pagination-bar">
                  <span className="pagination-info">
                    Page <strong>{page}</strong> of <strong>{totalPages}</strong> ({totalCount}{' '}
                    total)
                  </span>
                  <div className="pagination-actions">
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={!canGoPrev}
                      onClick={() => setPage((p) => Math.max(1, p - 1))}
                    >
                      <ChevronLeft size={15} aria-hidden="true" />
                      <span>Previous</span>
                    </button>
                    <button
                      type="button"
                      className="btn btn-secondary btn-sm"
                      disabled={!canGoNext}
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
        </section>
      )}

      <DisconnectInstallationModal
        installation={installationToDisconnect}
        onClose={() => setInstallationToDisconnect(null)}
        onDisconnected={handleDisconnected}
      />
    </div>
  );
}
