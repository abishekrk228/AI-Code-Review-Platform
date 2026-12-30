import { Loader2 } from 'lucide-react';
import { BrowserRouter, Navigate, Route, Routes } from 'react-router-dom';
import { AppLayout } from './components/AppLayout';
import { ProtectedRoute } from './components/ProtectedRoute';
import { AuthProvider, useAuth } from './context/AuthContext';
import { AuthPage } from './pages/AuthPage';
import { DashboardPage } from './pages/DashboardPage';
import { GitHubCallbackPage } from './pages/GitHubCallbackPage';
import { GitHubIntegrationPage } from './pages/GitHubIntegrationPage';
import { ProjectDetailsPage } from './pages/ProjectDetailsPage';
import { ProjectsPage } from './pages/ProjectsPage';
import type { AuthMode } from './types/auth';

function PublicAuthRoute({ initialMode }: { initialMode: AuthMode }) {
  const { isAuthenticated, isInitializing } = useAuth();

  if (isInitializing) {
    return (
      <div className="fullscreen-loader" role="status" aria-live="polite">
        <Loader2 className="spinner" size={28} aria-hidden="true" />
        <span>Loading...</span>
      </div>
    );
  }

  if (isAuthenticated) {
    return <Navigate to="/dashboard" replace />;
  }

  return <AuthPage initialMode={initialMode} />;
}

export default function App() {
  return (
    <AuthProvider>
      <BrowserRouter>
        <Routes>
          <Route path="/auth" element={<PublicAuthRoute initialMode="login" />} />
          <Route path="/login" element={<PublicAuthRoute initialMode="login" />} />
          <Route path="/register" element={<PublicAuthRoute initialMode="signup" />} />
          <Route path="/signup" element={<PublicAuthRoute initialMode="signup" />} />

          <Route
            element={
              <ProtectedRoute>
                <AppLayout />
              </ProtectedRoute>
            }
          >
            <Route path="/dashboard" element={<DashboardPage />} />
            <Route path="/projects" element={<ProjectsPage />} />
            <Route path="/projects/:id" element={<ProjectDetailsPage />} />
            <Route path="/integrations/github" element={<GitHubIntegrationPage />} />
            <Route path="/github/callback" element={<GitHubCallbackPage />} />
          </Route>

          <Route path="/" element={<Navigate to="/dashboard" replace />} />
          <Route path="*" element={<Navigate to="/dashboard" replace />} />
        </Routes>
      </BrowserRouter>
    </AuthProvider>
  );
}
