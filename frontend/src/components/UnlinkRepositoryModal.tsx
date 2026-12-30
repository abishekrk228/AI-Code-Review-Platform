import { AlertCircle, AlertTriangle, Loader2, Unlink, X } from 'lucide-react';
import { useEffect, useState } from 'react';
import { extractApiError, githubService } from '../services/githubService';

interface UnlinkRepositoryModalProps {
  isOpen: boolean;
  projectId: number;
  repoFullName: string;
  onClose: () => void;
  onUnlinked: () => void;
}

export function UnlinkRepositoryModal({
  isOpen,
  projectId,
  repoFullName,
  onClose,
  onUnlinked,
}: UnlinkRepositoryModalProps) {
  const [isUnlinking, setIsUnlinking] = useState(false);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (!isOpen) return;
    setError(null);
    setIsUnlinking(false);
  }, [isOpen]);

  useEffect(() => {
    if (!isOpen) return;
    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === 'Escape' && !isUnlinking) {
        onClose();
      }
    };
    window.addEventListener('keydown', handleKeyDown);
    return () => window.removeEventListener('keydown', handleKeyDown);
  }, [isOpen, isUnlinking, onClose]);

  if (!isOpen) {
    return null;
  }

  const handleConfirm = async () => {
    if (isUnlinking) return;
    setIsUnlinking(true);
    setError(null);

    try {
      await githubService.unlinkRepository(projectId);
      onUnlinked();
    } catch (err) {
      setError(extractApiError(err).message);
    } finally {
      setIsUnlinking(false);
    }
  };

  return (
    <div
      className="modal-overlay"
      role="dialog"
      aria-modal="true"
      aria-labelledby="unlink-repo-modal-title"
      onClick={() => {
        if (!isUnlinking) onClose();
      }}
    >
      <div className="modal-card modal-card-sm" onClick={(e) => e.stopPropagation()}>
        <div className="modal-header">
          <div className="delete-header-group">
            <span className="delete-icon-badge" aria-hidden="true">
              <AlertTriangle size={20} />
            </span>
            <div>
              <h2 id="unlink-repo-modal-title" className="modal-title">
                Unlink Repository
              </h2>
              <p className="modal-subtitle">Detach repository from this project</p>
            </div>
          </div>
          <button
            type="button"
            className="modal-close-btn"
            onClick={onClose}
            disabled={isUnlinking}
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
            Are you sure you want to unlink <strong>{repoFullName}</strong> from this project?
          </p>
          <p className="modal-subtitle">
            Your GitHub installation will remain connected and can still be linked to other
            projects.
          </p>
        </div>

        <div className="modal-actions">
          <button
            type="button"
            className="btn btn-secondary"
            onClick={onClose}
            disabled={isUnlinking}
          >
            Cancel
          </button>
          <button
            type="button"
            className="btn btn-danger"
            onClick={() => void handleConfirm()}
            disabled={isUnlinking}
          >
            {isUnlinking ? (
              <>
                <Loader2 className="spinner" size={16} aria-hidden="true" />
                <span>Unlinking...</span>
              </>
            ) : (
              <>
                <Unlink size={16} aria-hidden="true" />
                <span>Unlink</span>
              </>
            )}
          </button>
        </div>
      </div>
    </div>
  );
}
