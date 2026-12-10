import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { authApi, profileApi } from '../api/endpoints';
import { refreshSession, setAccessToken, setSessionExpiredHandler } from '../api/client';
import type { MeResponse } from '../api/types';
import { P } from '../lib/permissions';

export type AuthStatus = 'loading' | 'authenticated' | 'anonymous';

export interface AuthContextValue {
  status: AuthStatus;
  me: MeResponse | null;

  pendingMfa: { mfaToken?: string } | null;
  can: (permission: string) => boolean;
  isPlatformAdmin: boolean;
  login: (email: string, password: string) => Promise<'authenticated' | 'mfa'>;
  completeMfa: (code: string) => Promise<void>;
  expectMfaFromCookie: () => void;
  adoptExistingSession: () => Promise<boolean>;
  reloadProfile: () => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [status, setStatus] = useState<AuthStatus>('loading');
  const [me, setMe] = useState<MeResponse | null>(null);
  const [pendingMfa, setPendingMfa] = useState<{ mfaToken?: string } | null>(null);

  const clear = useCallback(() => {
    setAccessToken(null);
    setMe(null);
    setStatus('anonymous');
  }, []);

  const loadProfile = useCallback(async () => {
    const profile = await profileApi.me();
    setMe(profile);
    setStatus('authenticated');
  }, []);

  const adoptExistingSession = useCallback(async () => {
    const refreshed = await refreshSession();
    if (!refreshed?.accessToken) {
      clear();
      return false;
    }
    try {
      await loadProfile();
      return true;
    } catch {
      clear();
      return false;
    }
  }, [clear, loadProfile]);

  useEffect(() => {
    setSessionExpiredHandler(clear);
    void adoptExistingSession();
    return () => setSessionExpiredHandler(null);
  }, [adoptExistingSession, clear]);

  const login = useCallback(async (email: string, password: string) => {
    const response = await authApi.login(email, password);
    if (response.mfaRequired) {
      setPendingMfa({ mfaToken: response.mfaToken });
      return 'mfa' as const;
    }
    setAccessToken(response.accessToken ?? null);
    await loadProfile();
    return 'authenticated' as const;
  }, [loadProfile]);

  const completeMfa = useCallback(async (code: string) => {
    const response = await authApi.loginWithMfa(code, pendingMfa?.mfaToken);
    setPendingMfa(null);
    setAccessToken(response.accessToken ?? null);
    await loadProfile();
  }, [loadProfile, pendingMfa]);

  const expectMfaFromCookie = useCallback(() => setPendingMfa({}), []);

  const logout = useCallback(async () => {
    try {
      await authApi.logout();
    } finally {
      clear();
    }
  }, [clear]);

  const value = useMemo<AuthContextValue>(() => ({
    status,
    me,
    pendingMfa,
    can: (permission: string) => me?.permissions.includes(permission) ?? false,
    isPlatformAdmin: me?.permissions.includes(P.ORGANIZATION_CREATE) ?? false,
    login,
    completeMfa,
    expectMfaFromCookie,
    adoptExistingSession,
    reloadProfile: loadProfile,
    logout,
  }), [status, me, pendingMfa, login, completeMfa, expectMfaFromCookie, adoptExistingSession, loadProfile, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error('useAuth must be used inside AuthProvider');
  }
  return context;
}
