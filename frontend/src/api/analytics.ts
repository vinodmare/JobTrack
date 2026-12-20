import { api } from './client';
import type { AnalyticsResponse } from './types';

export const analyticsService = {
  dashboard: () => api.get<AnalyticsResponse>('/api/analytics').then((r) => r.data),
};
