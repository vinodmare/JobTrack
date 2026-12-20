import { api, authApi } from './client';
import type { AuthResponse, User } from './types';

export const authService = {
  register: (name: string, email: string, password: string) =>
    authApi.post<AuthResponse>('/api/auth/register', { name, email, password }).then((r) => r.data),
  login: (email: string, password: string) =>
    authApi.post<AuthResponse>('/api/auth/login', { email, password }).then((r) => r.data),
  me: () => api.get<User>('/api/auth/me').then((r) => r.data),
  logout: (refreshToken: string) => api.post<void>('/api/auth/logout', { refreshToken }).then(() => undefined),
  logoutAll: () => api.post<void>('/api/auth/logout-all').then(() => undefined),
  changePassword: (currentPassword: string, newPassword: string) =>
    api.post<AuthResponse>('/api/auth/password/change', { currentPassword, newPassword }).then((r) => r.data),
  requestPasswordReset: (email: string) => authApi.post<void>('/api/auth/password-reset/request', { email }).then(() => undefined),
  confirmPasswordReset: (token: string, newPassword: string) =>
    authApi.post<AuthResponse>('/api/auth/password-reset/confirm', { token, newPassword }).then((r) => r.data),
};
