import axios, {
  type AxiosAdapter,
  type AxiosError,
  type InternalAxiosRequestConfig,
} from 'axios';
import { tokenStore } from '../auth/tokenStore';
import type { ApiErrorBody, AuthResponse } from './types';

export const API_BASE_URL: string = (import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8080').replace(/\/+$/, '');

/** Public endpoints (login, register, refresh): no bearer header, no refresh-on-401 logic. */
export const authApi = axios.create({ baseURL: API_BASE_URL, headers: { 'Content-Type': 'application/json' } });

/** Protected endpoints: bearer token attached, one automatic refresh-and-retry on 401. */
export const api = axios.create({ baseURL: API_BASE_URL, headers: { 'Content-Type': 'application/json' } });

let onAuthFailure: () => void = () => {};
export function setAuthFailureHandler(handler: () => void): void {
  onAuthFailure = handler;
}

/** Test seam: replace the network layer of both clients. */
export function setAdapterForTests(adapter: AxiosAdapter | undefined): void {
  authApi.defaults.adapter = adapter;
  api.defaults.adapter = adapter;
}

let refreshInFlight: Promise<string> | null = null;

/**
 * Exchanges the stored refresh token for a new token pair. Concurrent callers share one request, so a burst
 * of 401s (or React StrictMode's double effect) results in a single /refresh call.
 */
export function refreshSession(): Promise<string> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      const refreshToken = tokenStore.getRefresh();
      if (!refreshToken) throw new Error('No refresh token');
      const { data } = await authApi.post<AuthResponse>('/api/auth/refresh', { refreshToken });
      tokenStore.setTokens(data.accessToken, data.refreshToken);
      return data.accessToken;
    })().finally(() => {
      refreshInFlight = null;
    });
  }
  return refreshInFlight;
}

api.interceptors.request.use((config) => {
  const token = tokenStore.getAccess();
  if (token) config.headers.set('Authorization', `Bearer ${token}`);
  return config;
});

type RetriableConfig = InternalAxiosRequestConfig & { _retried?: boolean };

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const original = error.config as RetriableConfig | undefined;
    if (error.response?.status === 401 && original && !original._retried) {
      original._retried = true; // refresh at most once per request, so a second 401 can never loop
      let newAccessToken: string;
      try {
        newAccessToken = await refreshSession();
      } catch {
        // The refresh token is missing, expired or rejected: the session is over.
        tokenStore.clear();
        onAuthFailure();
        return Promise.reject(error);
      }
      original.headers.set('Authorization', `Bearer ${newAccessToken}`);
      return api(original);
    }
    return Promise.reject(error);
  },
);

export function getErrorMessage(error: unknown, fallback = 'Something went wrong. Please try again.'): string {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data as Partial<ApiErrorBody> | undefined;
    if (body?.message) return body.message;
    if (!error.response) return 'Cannot reach the server. Check your connection and try again.';
  }
  return fallback;
}

export function getFieldErrors(error: unknown): Record<string, string> {
  if (axios.isAxiosError(error)) {
    const body = error.response?.data as Partial<ApiErrorBody> | undefined;
    const result: Record<string, string> = {};
    for (const fe of body?.fieldErrors ?? []) result[fe.field] = fe.message;
    return result;
  }
  return {};
}
