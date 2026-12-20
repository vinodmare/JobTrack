import { api } from './client';
import type { EmailStatusSuggestion, GmailConnectionStatus, NotificationPreferences } from './types';

export const notificationService = {
  preferences: () => api.get<NotificationPreferences>('/api/notifications/preferences').then((r) => r.data),
  updatePreferences: (value: Omit<NotificationPreferences, 'updatedAt'>) => api.put<NotificationPreferences>('/api/notifications/preferences', value).then((r) => r.data),
  gmailStatus: () => api.get<GmailConnectionStatus>('/api/email/gmail').then((r) => r.data),
  connectGmail: () => api.post<{ authorizationUrl: string }>('/api/email/gmail/connect').then((r) => r.data),
  disconnectGmail: () => api.delete<void>('/api/email/gmail').then(() => undefined),
  suggestions: () => api.get<EmailStatusSuggestion[]>('/api/email/suggestions').then((r) => r.data),
  scanEmail: (subject: string, sender: string, body: string) => api.post<EmailStatusSuggestion>('/api/email/suggestions/scan', { subject, sender, body }).then((r) => r.data),
  acceptSuggestion: (id: number) => api.post<void>(`/api/email/suggestions/${id}/accept`).then(() => undefined),
  dismissSuggestion: (id: number) => api.post<void>(`/api/email/suggestions/${id}/dismiss`).then(() => undefined),
};
