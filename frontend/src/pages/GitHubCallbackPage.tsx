import { AlertCircle, ArrowLeft, Loader2 } from 'lucide-react';
import { useEffect, useRef, useState } from 'react';
import { Link, useNavigate, useSearchParams } from 'react-router-dom';
import { extractApiError, githubService } from '../services/githubService';

export function GitHubCallbackPage() {
  const [searchParams] = useSearchParams();
  const navigate = useNavigate();
  const hasSubmittedRef = useRef(false);

  const [errorMessage, setErrorMessage] = useState<string | null>(null);

  useEffect(() => {
    // Guard against React StrictMode double-invocation for single-use state token
    if (hasSubmittedRef.current) return;
    hasSubmittedRef.current = true;

    const rawInstallationId = searchParams.get('installation_id')?.trim() ?? '';
    const state = searchParams.get('state')?.trim() ?? '';
    const setupAction = searchParams.get('setup_action')?.trim().toLowerCase() ?? '';

    if (setupAction === 'update') {
      navigate('/integrations/github', {
        replace: true,
        state: {
          notice: {
            type: 'success',
            message: 'GitHub App installation settings were updated.',
          },
        },
      });
      return;
    }

    if (setupAction !== 'install') {
      setErrorMessage('Invalid or unsupported GitHub setup action.');
      return;
    }

    if (!rawInstallationId || !/^\d+$/.test(rawInstallationId)) {
      setErrorMessage('Missing or invalid GitHub installation ID in callback URL.');
      return;
    }

    const installationId = Number(rawInstallationId);
    if (!Number.isSafeInteger(installationId) || installationId <= 0) {
      setErrorMessage('Invalid GitHub installation ID in callback URL.');
      return;
    }

    if (!state) {
      setErrorMessage('Missing installation verification state in callback URL.');
      return;
    }

    githubService
      .completeInstallation({ installationId, state })
      .then((installation) => {
        navigate('/integrations/github', {
          replace: true,
          state: {
            notice: {
              type: 'success',
              message: `Connected GitHub account "${installation.accountLogin}" successfully.`,
            },
          },
        });
      })
      .catch((err) => {
        setErrorMessage(extractApiError(err).message);
      });
  }, [navigate, searchParams]);

  return (
    <div className="page-container">
      {errorMessage ? (
        <div className="state-card state-error" role="alert">
          <span className="delete-icon-badge" aria-hidden="true">
            <AlertCircle size={24} />
          </span>
          <h1 className="state-title">GitHub Connection Failed</h1>
          <p className="state-desc">{errorMessage}</p>
          <div className="state-actions">
            <Link to="/integrations/github" className="btn btn-primary">
              <ArrowLeft size={16} aria-hidden="true" />
              <span>Back to GitHub Integrations</span>
            </Link>
          </div>
        </div>
      ) : (
        <div className="state-card" role="status" aria-live="polite">
          <Loader2 className="spinner state-spinner" size={30} aria-hidden="true" />
          <h1 className="state-title">Completing GitHub Connection...</h1>
          <p className="state-desc">
            Verifying your GitHub App installation securely with the server.
          </p>
        </div>
      )}
    </div>
  );
}
