import { Code2, GitPullRequest, ShieldCheck, Sparkles } from 'lucide-react';
import { useState } from 'react';
import { useLocation, useNavigate } from 'react-router-dom';
import { LoginForm } from '../components/LoginForm';
import { RegisterForm } from '../components/RegisterForm';
import type { AuthMode } from '../types/auth';

interface AuthPageProps {
  initialMode?: AuthMode;
}

interface LocationState {
  from?: {
    pathname?: string;
  };
}

export function AuthPage({ initialMode = 'login' }: AuthPageProps) {
  const [mode, setMode] = useState<AuthMode>(initialMode);
  const [prefillEmail, setPrefillEmail] = useState<string>('');
  const [successBanner, setSuccessBanner] = useState<string | null>(null);
  const navigate = useNavigate();
  const location = useLocation();

  const state = location.state as LocationState | null;
  const redirectTarget =
    state?.from?.pathname && state.from.pathname !== '/auth'
      ? state.from.pathname
      : '/dashboard';

  const switchMode = (nextMode: AuthMode) => {
    if (nextMode === mode) return;
    setMode(nextMode);
    if (nextMode === 'signup') {
      setSuccessBanner(null);
    }
  };

  const handleRegistered = (email: string) => {
    setPrefillEmail(email);
    setSuccessBanner('Account created successfully! Please sign in with your credentials.');
    setMode('login');
  };

  const handleAuthenticated = () => {
    navigate(redirectTarget, { replace: true });
  };

  return (
    <div className="auth-shell">
      <div className="auth-backdrop" aria-hidden="true">
        <div className="glow glow-primary" />
        <div className="glow glow-secondary" />
        <div className="grid-pattern" />
      </div>

      <main className="auth-layout">
        <section className="brand-panel" aria-label="Platform overview">
          <div className="brand-mark">
            <span className="brand-icon">
              <Code2 size={22} aria-hidden="true" />
            </span>
            <span className="brand-name">CodeReview AI</span>
          </div>

          <div className="brand-copy">
            <span className="brand-badge">
              <Sparkles size={13} aria-hidden="true" />
              AI-Powered Code Intelligence
            </span>
            <h1 className="brand-headline">
              Ship cleaner code with instant, context-aware reviews.
            </h1>
            <p className="brand-description">
              Catch subtle bugs, security vulnerabilities, and performance bottlenecks before every
              merge — directly inside your engineering workflow.
            </p>
          </div>

          <div className="code-preview" aria-hidden="true">
            <div className="code-preview-header">
              <div className="window-dots">
                <span />
                <span />
                <span />
              </div>
              <span className="preview-file">auth/TokenValidator.java</span>
              <span className="preview-chip">AI Review</span>
            </div>
            <pre className="code-preview-body">
              <code>
                <span className="code-line code-removed">
                  - if (token.equals(expected)) return true;
                </span>
                <span className="code-line code-added">
                  + return MessageDigest.isEqual(a, b);
                </span>
                <span className="code-comment">
                  // Constant-time comparison prevents timing attacks
                </span>
              </code>
            </pre>
          </div>

          <ul className="feature-list">
            <li>
              <ShieldCheck size={18} aria-hidden="true" />
              <div>
                <strong>Security-first analysis</strong>
                <span>Detect auth flaws, injection risks, and leaked secrets early.</span>
              </div>
            </li>
            <li>
              <GitPullRequest size={18} aria-hidden="true" />
              <div>
                <strong>Automated PR feedback</strong>
                <span>Actionable inline suggestions tailored to your codebase.</span>
              </div>
            </li>
          </ul>
        </section>

        <section className="form-panel" aria-label="Authentication">
          <div className="auth-card">
            <div className="mode-switcher" role="tablist" aria-label="Authentication mode">
              <span
                className={`mode-indicator ${mode === 'signup' ? 'is-signup' : ''}`}
                aria-hidden="true"
              />
              <button
                type="button"
                role="tab"
                aria-selected={mode === 'login'}
                className={`mode-tab ${mode === 'login' ? 'active' : ''}`}
                onClick={() => switchMode('login')}
              >
                Login
              </button>
              <button
                type="button"
                role="tab"
                aria-selected={mode === 'signup'}
                className={`mode-tab ${mode === 'signup' ? 'active' : ''}`}
                onClick={() => switchMode('signup')}
              >
                Sign Up
              </button>
            </div>

            <div className="form-stage" key={mode}>
              {mode === 'login' ? (
                <LoginForm
                  initialEmail={prefillEmail}
                  successBanner={successBanner}
                  onSuccessBannerDismiss={() => setSuccessBanner(null)}
                  onSwitchToSignup={() => switchMode('signup')}
                  onAuthenticated={handleAuthenticated}
                />
              ) : (
                <RegisterForm
                  onRegistered={handleRegistered}
                  onSwitchToLogin={() => switchMode('login')}
                />
              )}
            </div>
          </div>

          <p className="auth-footer">
            Protected with BCrypt hashing, JWT authentication &amp; server-side token revocation.
          </p>
        </section>
      </main>
    </div>
  );
}
