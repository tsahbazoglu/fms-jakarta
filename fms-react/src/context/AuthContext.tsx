import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { ApiClientError, setStoredToken } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { BrandingDto, NavigationModuleDto, UserContextDto } from '../api/types';

const BACKEND_ORIGIN =
  (import.meta.env.VITE_API_TARGET as string | undefined) || 'http://localhost:8080';

export function buildOidcLoginUrl(): string {
  const returnTo = encodeURIComponent(window.location.href);
  return `${BACKEND_ORIGIN.replace(/\/$/, '')}/react-login?returnTo=${returnTo}`;
}

interface AuthState {
  user: UserContextDto | null;
  branding: BrandingDto | null;
  modules: NavigationModuleDto[];
  loading: boolean;
  error: string | null;
  hasRole: (role: string) => boolean;
  redirectToOidcLogin: () => void;
  signOut: () => void;
  refresh: () => Promise<void>;
}

const AuthContext = createContext<AuthState | undefined>(undefined);

export const AuthProvider: React.FC<{ children: React.ReactNode }> = ({ children }) => {
  const [user, setUser] = useState<UserContextDto | null>(null);
  const [branding, setBranding] = useState<BrandingDto | null>(null);
  const [modules, setModules] = useState<NavigationModuleDto[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const redirectToOidcLogin = useCallback(() => {
    window.location.href = buildOidcLoginUrl();
  }, []);

  const loadSession = useCallback(async (): Promise<boolean> => {
    setLoading(true);
    setError(null);
    try {
      const currentUser = await fmsApi.getCurrentUser();
      setUser(currentUser);

      const [brandingRes, modulesRes] = await Promise.allSettled([
        fmsApi.getBranding(),
        fmsApi.getNavigationModules(),
      ]);

      if (brandingRes.status === 'fulfilled') {
        setBranding(brandingRes.value);
      }
      if (modulesRes.status === 'fulfilled' && Array.isArray(modulesRes.value)) {
        setModules(modulesRes.value);
      }
      return true;
    } catch (err) {
      setUser(null);
      setModules([]);
      if (err instanceof ApiClientError && err.status === 401) {
        window.location.replace(buildOidcLoginUrl());
        return false;
      }
      if (err instanceof ApiClientError) {
        setError(err.message);
      }
      return false;
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    void loadSession();
  }, [loadSession]);

  const signOut = useCallback(() => {
    setStoredToken(null);
    setUser(null);
    setModules([]);
    window.location.href = `${BACKEND_ORIGIN.replace(/\/$/, '')}/logout`;
  }, []);

  const hasRole = useCallback(
    (role: string) => Boolean(user?.roles?.includes(role)),
    [user]
  );

  return (
    <AuthContext.Provider
      value={{
        user,
        branding,
        modules,
        loading,
        error,
        hasRole,
        redirectToOidcLogin,
        signOut,
        refresh: async () => {
          await loadSession();
        },
      }}
    >
      {children}
    </AuthContext.Provider>
  );
};

export function useAuth(): AuthState {
  const ctx = useContext(AuthContext);
  if (!ctx) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return ctx;
}
