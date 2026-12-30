import {
  Activity,
  Code2,
  FolderKanban,
  GitBranch,
  LayoutDashboard,
  Loader2,
  LogOut,
  Menu,
  X,
} from 'lucide-react';
import { useEffect, useState } from 'react';
import { NavLink, Outlet, useNavigate } from 'react-router-dom';
import { useAuth } from '../context/AuthContext';
import { authService } from '../services/authService';

export function AppLayout() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();
  const [sidebarOpen, setSidebarOpen] = useState(false);
  const [isLoggingOut, setIsLoggingOut] = useState(false);
  const [backendStatus, setBackendStatus] = useState<'checking' | 'online' | 'offline'>('checking');

  useEffect(() => {
    let active = true;
    authService
      .checkHealth()
      .then(() => {
        if (active) setBackendStatus('online');
      })
      .catch(() => {
        if (active) setBackendStatus('offline');
      });

    return () => {
      active = false;
    };
  }, []);

  const handleLogout = async () => {
    setIsLoggingOut(true);
    try {
      await logout();
    } finally {
      setIsLoggingOut(false);
      setSidebarOpen(false);
      navigate('/auth', { replace: true });
    }
  };

  const initials = (user?.username ?? 'U')
    .split(/[\s._-]+/)
    .filter(Boolean)
    .slice(0, 2)
    .map((part) => part[0]?.toUpperCase() ?? '')
    .join('');

  return (
    <div className="app-shell">
      {sidebarOpen && (
        <div
          className="sidebar-backdrop"
          aria-hidden="true"
          onClick={() => setSidebarOpen(false)}
        />
      )}

      <aside className={`app-sidebar ${sidebarOpen ? 'is-open' : ''}`} aria-label="Main navigation">
        <div className="sidebar-top">
          <NavLink
            to="/dashboard"
            className="brand-mark brand-link"
            onClick={() => setSidebarOpen(false)}
          >
            <span className="brand-icon">
              <Code2 size={20} aria-hidden="true" />
            </span>
            <span className="brand-name">CodeReview AI</span>
          </NavLink>

          <button
            type="button"
            className="sidebar-close-btn"
            onClick={() => setSidebarOpen(false)}
            aria-label="Close navigation menu"
          >
            <X size={18} aria-hidden="true" />
          </button>
        </div>

        <nav className="sidebar-nav">
          <span className="sidebar-section-label">Workspace</span>
          <NavLink
            to="/dashboard"
            className={({ isActive }) => `sidebar-link ${isActive ? 'active' : ''}`}
            onClick={() => setSidebarOpen(false)}
          >
            <LayoutDashboard size={18} aria-hidden="true" />
            <span>Dashboard</span>
          </NavLink>

          <NavLink
            to="/projects"
            className={({ isActive }) => `sidebar-link ${isActive ? 'active' : ''}`}
            onClick={() => setSidebarOpen(false)}
          >
            <FolderKanban size={18} aria-hidden="true" />
            <span>Projects</span>
          </NavLink>

          <NavLink
            to="/integrations/github"
            className={({ isActive }) => `sidebar-link ${isActive ? 'active' : ''}`}
            onClick={() => setSidebarOpen(false)}
          >
            <GitBranch size={18} aria-hidden="true" />
            <span>GitHub</span>
          </NavLink>
        </nav>

        <div className="sidebar-footer">
          <div className={`sidebar-api-status status-${backendStatus}`}>
            <Activity size={13} aria-hidden="true" />
            <span>
              {backendStatus === 'checking' && 'Checking API...'}
              {backendStatus === 'online' && 'Backend connected'}
              {backendStatus === 'offline' && 'Backend unreachable'}
            </span>
          </div>

          <div className="sidebar-user">
            <span className="user-avatar" aria-hidden="true">
              {initials || 'U'}
            </span>
            <div className="user-meta">
              <span className="user-name">{user?.username}</span>
              <span className="user-email">{user?.email}</span>
            </div>
          </div>

          <button
            type="button"
            className="logout-button sidebar-logout"
            onClick={handleLogout}
            disabled={isLoggingOut}
          >
            {isLoggingOut ? (
              <>
                <Loader2 className="spinner" size={16} aria-hidden="true" />
                <span>Logging out...</span>
              </>
            ) : (
              <>
                <LogOut size={16} aria-hidden="true" />
                <span>Logout</span>
              </>
            )}
          </button>
        </div>
      </aside>

      <div className="app-content-area">
        <header className="mobile-topbar">
          <button
            type="button"
            className="menu-toggle-btn"
            onClick={() => setSidebarOpen(true)}
            aria-label="Open navigation menu"
            aria-expanded={sidebarOpen}
          >
            <Menu size={20} aria-hidden="true" />
          </button>

          <NavLink to="/dashboard" className="brand-mark brand-link">
            <span className="brand-icon brand-icon-sm">
              <Code2 size={16} aria-hidden="true" />
            </span>
            <span className="brand-name">CodeReview AI</span>
          </NavLink>

          <span className={`status-dot status-dot-${backendStatus}`} title={`API ${backendStatus}`} />
        </header>

        <main className="app-main">
          <Outlet />
        </main>
      </div>
    </div>
  );
}
