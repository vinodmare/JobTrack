import { api } from './client';
import type { CareerGuidanceResponse } from './types';

export const careerGuidanceService = {
  generate: (resumeId: number, targetRole: string, jobDescription: string) =>
    api.post<CareerGuidanceResponse>('/api/ai/career-guidance', { resumeId, targetRole, jobDescription }).then((r) => r.data),
  history: (resumeId: number) => api.get<CareerGuidanceResponse[]>('/api/ai/career-guidance/history', { params: { resumeId } }).then((r) => r.data),
};
