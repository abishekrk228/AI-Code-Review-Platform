import { AlertCircle, AlertTriangle, Loader2, Unplug, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { extractApiError, githubService } from '../services/githubService';
import type { GitHubInstallationResponse } from '../types/github';

interface DisconnectInstallationModalProps {
  installation: GitHubInstallationResponse | null;
  onClose: () => void;
  onDisconnected: (installation: GitHubInstallationResponse) => void;
}

export function DisconnectInstallationModal({
  installation,
  onClose,
  onDisconnected,
}: DisconnectInstallationModalProps) {
  const [isDisconnecting, setIsDisconnecting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!installation) return;
    setError(null);
    setIsDisconnecting(false);
  }, [installation]);

  useEffect(() => {
    if (!installation) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !isDisconnecting) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [installation, isDisconnecting, onClose]);

  if (!installation) {
    return null;
  }

  const handleConfirm = async () => {
    if (isDisconnecting) return;
    setIsDisconnecting(true);
    setError(null);

    try {
      await githubService.disconnectInstallation(installation.installationId);
      onDisconnected(installation);
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setIsDisconnecting(false);
    }
  };

  return (
    <div
      className="modal-overlay"
      role="dialog"
      aria-modal="true"
      aria-labelledby="disconnect-installation-title"
      onClick={() => {
        if (!isDisconnecting) onClose();
      }}
    >
      <div className="modal-card modal-card-sm" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div className="delete-header-group">
            <span className="delete-icon-badge" aria-hidden="true">
              <AlertTriangle size={20} />
            </span>
            <div>
              <h2 id="disconnect-installation-title" className="modal-title">
                Disconnect GitHub Installation
              </h2>
              <p className="modal-subtitle">
                Remove connection from CodeReview AI
              </p>
            </div>
          </div>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            disabled={isDisconnecting}
            aria-label="Close modal"
          >
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        <div className="delete-modal-body">
          {error && (
            <div className="alert alert-error" role="alert">
              <AlertCircle size={18} aria-hidden="true" />
              <span>{error}</span>
            </div>
          )}

          <p className="delete-message">
            Disconnect <strong>{installation.accountLogin}</strong> (installation{' '}
            <code>#{installation.installationId}</code>)?
          </p>
          <p className="modal-subtitle">
            This removes the installation and any associated project repository links from this
            platform. It does <strong>not</strong> uninstall the GitHub App on GitHub.
          </p>
        </div>

        <div className="modal-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onClose}
            disabled={isDisconnecting}
          >
            Cancel
          </button>
          <button
            type="button"
            className="btn btn-danger"
            onClick={() => void handleConfirm()}
            disabled={isDisconnecting}
          >
            {isDisconnecting ? (
              <>
                <Loader2 className="spinner" size={16} aria-hidden="true" />
                <span>Disconnecting...</span>
              </>
            ) : (
              <>
                <Unplug size={16} aria-hidden="true" />
                <span>Disconnect</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
