import { useQueryClient } from '@tanstack/react-query';
import { createContext, useCallback, useContext, useEffect, useMemo, useState, type ReactNode } from 'react';
import { authService } from '../api/auth';
import { refreshSession, setAuthFailureHandler } from '../api/client';
import type { AuthResponse, User } from '../api/types';
import { useToast } from '../components/Toast';
import { tokenStore } from './tokenStore';

interface AuthContextValue {
  user: User | null;
  /** true while a stored session is being restored on page load */
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (name: string, email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  logoutAll: () => Promise<void>;
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>;
  confirmPasswordReset: (token: string, newPassword: string) => Promise<void>;
}

const AuthContext = createContext<AuthContextValue | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState<boolean>(() => tokenStore.getRefresh() !== null);
  const queryClient = useQueryClient();
  const toast = useToast();

  // Restore the session after a reload: refresh token -> new access token -> current user.
  useEffect(() => {
    let cancelled = false;
    if (tokenStore.getRefresh() === null) {
      setLoading(false);
      return;
    }
    (async () => {
      try {
        await refreshSession();
        const me = await authService.me();
        if (!cancelled) setUser(me);
      } catch {
        tokenStore.clear();
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  // Called by the Axios interceptor when a refresh fails: the session is over.
  useEffect(() => {
    setAuthFailureHandler(() => {
      queryClient.clear();
      setUser(null);
      toast.error('Your session has expired. Please sign in again.');
    });
    return () => setAuthFailureHandler(() => {});
  }, [queryClient, toast]);

  const adopt = useCallback((auth: AuthResponse) => {
    tokenStore.setTokens(auth.accessToken, auth.refreshToken);
    setUser(auth.user);
  }, []);

  const login = useCallback(
    async (email: string, password: string) => adopt(await authService.login(email, password)),
    [adopt],
  );
  const register = useCallback(
    async (name: string, email: string, password: string) => adopt(await authService.register(name, email, password)),
    [adopt],
  );
  const clearSession = useCallback(() => {
    tokenStore.clear();
    queryClient.clear();
    setUser(null);
  }, [queryClient]);
  const logout = useCallback(async () => {
    const refresh = tokenStore.getRefresh();
    try { if (refresh) await authService.logout(refresh); } finally { clearSession(); }
  }, [clearSession]);
  const logoutAll = useCallback(async () => {
    try { await authService.logoutAll(); } finally { clearSession(); }
  }, [clearSession]);

  const changePassword = useCallback(async (currentPassword: string, newPassword: string) => {
    adopt(await authService.changePassword(currentPassword, newPassword));
  }, [adopt]);
  const confirmPasswordReset = useCallback(async (token: string, newPassword: string) => {
    adopt(await authService.confirmPasswordReset(token, newPassword));
  }, [adopt]);

  const value = useMemo(() => ({ user, loading, login, register, logout, logoutAll, changePassword, confirmPasswordReset }),
    [user, loading, login, register, logout, logoutAll, changePassword, confirmPasswordReset]);
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error('useAuth must be used inside AuthProvider');
  return ctx;
}
