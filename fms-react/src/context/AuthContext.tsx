import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { ApiClientError, setStoredToken } from '../api/client';
import { fmsApi } from '../api/endpoints';
import type { BrandingDto, NavigationModuleDto, UserContextDto } from '../api/types';

interface AuthState {
  user: UserContextDto | null;
  branding: BrandingDto | null;
  modules: NavigationModuleDto[];
  loading: boolean;
  error: string | null;
  hasRole: (role: string) => boolean;
  signInWithToken: (token: string) => Promise<boolean>;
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
      if (err instanceof ApiClientError && err.status !== 401) {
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

  const signInWithToken = useCallback(
    async (token: string): Promise<boolean> => {
      setStoredToken(token);
      const ok = await loadSession();
      if (!ok) {
        setStoredToken(null);
        setError('Kimlik doğrulama başarısız. Lütfen geçerli bir erişim jetonu girin.');
      }
      return ok;
    },
    [loadSession]
  );

  const signOut = useCallback(() => {
    setStoredToken(null);
    setUser(null);
    setModules([]);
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
        signInWithToken,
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
