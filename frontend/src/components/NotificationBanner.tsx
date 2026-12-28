import { AlertCircle, CheckCircle2, X } from 'lucide-react';

interface NotificationBannerProps {
  type: 'success' | 'error';
  message: string;
  onDismiss?: () => void;
}

export function NotificationBanner({ type, message, onDismiss }: NotificationBannerProps) {
  return (
    <div
      className={`toast-banner toast-${type}`}
      role={type === 'error' ? 'alert' : 'status'}
      aria-live="polite"
    >
      <div className="toast-content">
        {type === 'success' ? (
          <CheckCircle2 size={18} aria-hidden="true" />
        ) : (
          <AlertCircle size={18} aria-hidden="true" />
        )}
        <span>{message}</span>
      </div>
      {onDismiss && (
        <button
          type="button"
          className="toast-dismiss"
          onClick={onDismiss}
          aria-label="Dismiss notification"
        >
          <X size={16} aria-hidden="true" />
        </button>
      )}
    </div>
  );
}
