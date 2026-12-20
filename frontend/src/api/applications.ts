import { api } from './client';
import type {
  Application,
  ApplicationInput,
  ApplicationStatus,
  Interview,
  InterviewInput,
  ListParams,
  PageResponse,
  Stats,
  StatusHistoryEntry,
  UpcomingInterview,
} from './types';

export const applicationService = {
  list: (params: ListParams) =>
    api
      .get<PageResponse<Application>>('/api/applications', {
        params: {
          q: params.q || undefined,
          status: params.status || undefined,
          sort: params.sort || undefined,
          page: params.page ?? 0,
          size: params.size ?? 10,
        },
      })
      .then((r) => r.data),
  archived: (page = 0, size = 20) => api.get<PageResponse<Application>>('/api/applications/archived', { params: { page, size } }).then((r) => r.data),
  history: (id: number) => api.get<StatusHistoryEntry[]>(`/api/applications/${id}/history`).then((r) => r.data),
  restore: (id: number) => api.post<Application>(`/api/applications/${id}/restore`).then((r) => r.data),
  exportCsv: () => api.get<Blob>('/api/applications/export.csv', { responseType: 'blob' }).then((r) => r.data),
  stats: () => api.get<Stats>('/api/applications/stats').then((r) => r.data),
  get: (id: number) => api.get<Application>(`/api/applications/${id}`).then((r) => r.data),
  create: (input: ApplicationInput) => api.post<Application>('/api/applications', input).then((r) => r.data),
  update: (id: number, input: ApplicationInput) =>
    api.put<Application>(`/api/applications/${id}`, input).then((r) => r.data),
  changeStatus: (id: number, status: ApplicationStatus) =>
    api.patch<Application>(`/api/applications/${id}/status`, { status }).then((r) => r.data),
  archive: (id: number) => api.delete<void>(`/api/applications/${id}`).then(() => undefined),
};

export const interviewService = {
  upcoming: () => api.get<UpcomingInterview[]>('/api/dashboard/upcoming-interviews').then((r) => r.data),
  list: (applicationId: number) =>
    api.get<Interview[]>(`/api/applications/${applicationId}/interviews`).then((r) => r.data),
  create: (applicationId: number, input: InterviewInput) =>
    api.post<Interview>(`/api/applications/${applicationId}/interviews`, input).then((r) => r.data),
  update: (applicationId: number, id: number, input: InterviewInput) =>
    api.put<Interview>(`/api/applications/${applicationId}/interviews/${id}`, input).then((r) => r.data),
  remove: (applicationId: number, id: number) =>
    api.delete<void>(`/api/applications/${applicationId}/interviews/${id}`).then(() => undefined),
};
