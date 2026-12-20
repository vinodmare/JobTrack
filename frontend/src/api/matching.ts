import { api } from './client';
import type { JobMatch, MatchPreferences, RecommendationHistory } from './types';

export const matchingService = {
  list: () => api.get<JobMatch[]>('/api/matches').then((r) => r.data),
  recommendations: () => api.get<RecommendationHistory[]>('/api/matches/recommendations').then((r) => r.data),
  preferences: () => api.get<MatchPreferences>('/api/matches/preferences').then((r) => r.data),
  updatePreferences: (input: Omit<MatchPreferences, 'updatedAt'>) =>
    api.put<MatchPreferences>('/api/matches/preferences', input).then((r) => r.data),
};
