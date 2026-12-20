import { api } from './client';
import type { Application, DiscoveredJob, JSearchJob, JSearchPageResponse, JSearchParams, JobSearchParams, JobSource, PageResponse, SavedSearch, SavedSearchInput } from './types';

export const jobService = {
  liveSearch: (params: JSearchParams) => api.get<JSearchPageResponse>('/api/jobs/search', { params }).then((r) => r.data),
  liveJobDetails: (jobId: string, country?: string) => api.get<JSearchJob>('/api/jobs/job-details', { params: { job_id: jobId, country } }).then((r) => r.data),
  trackLive: (jobId: string, country?: string) => api.post<Application>('/api/jobs/search/track', { jobId, country }).then((r) => r.data),
  search: (params: JobSearchParams) => api.get<PageResponse<DiscoveredJob>>('/api/jobs', { params }).then((r) => r.data),
  sources: () => api.get<JobSource[]>('/api/jobs/sources').then((r) => r.data),
  track: (id: number) => api.post<Application>(`/api/jobs/${id}/track`).then((r) => r.data),
  dismiss: (id: number) => api.post<void>(`/api/jobs/${id}/dismiss`).then(() => undefined),
  savedSearches: () => api.get<SavedSearch[]>('/api/saved-searches').then((r) => r.data),
  createSavedSearch: (input: SavedSearchInput) => api.post<SavedSearch>('/api/saved-searches', input).then((r) => r.data),
  updateSavedSearch: (id: number, input: SavedSearchInput) => api.put<SavedSearch>(`/api/saved-searches/${id}`, input).then((r) => r.data),
  deleteSavedSearch: (id: number) => api.delete<void>(`/api/saved-searches/${id}`).then(() => undefined),
};
