import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from 'react';
import { onUnauthorized } from '../services/api';
import { authService } from '../services/authService';
import type { LoginRequest, RegisterRequest, User } from '../types/auth';
import { tokenStorage } from '../utils/tokenStorage';

interface AuthContextValue {
  user: User | null;
  token: string | null;
  isAuthenticated: boolean;
  isInitializing: boolean;
  login: (payload: LoginRequest) => Promise<User>;
  register: (payload: RegisterRequest) => Promise<User>;
  logout: () => Promise<void>;
  refreshUser: () => Promise<User | null>;
}

const AuthContext = createContext<AuthContextValue | undefined>(undefined);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState<string | null>(() => tokenStorage.get());
  const [user, setUser] = useState<User | null>(null);
  const [isInitializing, setIsInitializing] = useState<boolean>(() => Boolean(tokenStorage.get()));

  const clearSession = useCallback(() => {
    tokenStorage.clear();
    setToken(null);
    setUser(null);
  }, []);

  useEffect(() => {
    return onUnauthorized(() => {
      setToken(null);
      setUser(null);
    });
  }, []);

  const refreshUser = useCallback(async (): Promise<User | null> => {
    const storedToken = tokenStorage.get();
    if (!storedToken) {
      clearSession();
      return null;
    }

    try {
      const currentUser = await authService.getCurrentUser();
      setToken(storedToken);
      setUser(currentUser);
      return currentUser;
    } catch {
      clearSession();
      return null;
    }
  }, [clearSession]);

  useEffect(() => {
    let active = true;

    async function hydrateSession() {
      const storedToken = tokenStorage.get();
      if (!storedToken) {
        if (active) setIsInitializing(false);
        return;
      }

      try {
        const currentUser = await authService.getCurrentUser();
        if (active) {
          setToken(storedToken);
          setUser(currentUser);
        }
      } catch {
        if (active) {
          clearSession();
        }
      } finally {
        if (active) {
          setIsInitializing(false);
        }
      }
    }

    hydrateSession();
    return () => {
      active = false;
    };
  }, [clearSession]);

  const login = useCallback(async (payload: LoginRequest): Promise<User> => {
    const authResponse = await authService.login({
      email: payload.email.trim().toLowerCase(),
      password: payload.password,
    });
    tokenStorage.set(authResponse.token);
    setToken(authResponse.token);
    setUser(authResponse.user);
    return authResponse.user;
  }, []);

  const register = useCallback(async (payload: RegisterRequest): Promise<User> => {
    return authService.register({
      username: payload.username.trim(),
      email: payload.email.trim().toLowerCase(),
      password: payload.password,
    });
  }, []);

  const logout = useCallback(async (): Promise<void> => {
    try {
      if (tokenStorage.get()) {
        await authService.logout();
      }
    } catch {
      // Clear local session even if the token is already expired or server is unreachable.
    } finally {
      clearSession();
    }
  }, [clearSession]);

  const value = useMemo<AuthContextValue>(
    () => ({
      user,
      token,
      isAuthenticated: Boolean(token && user),
      isInitializing,
      login,
      register,
      logout,
      refreshUser,
    }),
    [user, token, isInitializing, login, register, logout, refreshUser]
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used within an AuthProvider');
  }
  return context;
}
