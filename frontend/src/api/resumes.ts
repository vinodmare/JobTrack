import { api } from './client';
import type { Resume, ResumeAnalysis, ResumeAnalysisRequest, ResumeDetail } from './types';

export const resumeService = {
  async list(): Promise<Resume[]> {
    const { data } = await api.get<Resume[]>('/api/resumes');
    return data;
  },
  async get(id: number): Promise<ResumeDetail> {
    const { data } = await api.get<ResumeDetail>(`/api/resumes/${id}`);
    return data;
  },
  async upload(file: File, onProgress?: (percent: number) => void): Promise<ResumeDetail> {
    const form = new FormData();
    form.append('file', file);
    const { data } = await api.post<ResumeDetail>('/api/resumes', form, { headers: { 'Content-Type': undefined }, onUploadProgress: (event) => { if (event.total) onProgress?.(Math.round(event.loaded * 100 / event.total)); } });
    return data;
  },
  async uploadAndAnalyze(file: File, request: ResumeAnalysisRequest, onProgress?: (percent: number) => void): Promise<ResumeAnalysis> {
    const form = new FormData(); form.append('file', file);
    if (request.targetRole) form.append('targetRole', request.targetRole);
    if (request.jobDescription) form.append('jobDescription', request.jobDescription);
    const { data } = await api.post<ResumeAnalysis>('/api/resumes/analyze', form, { headers: { 'Content-Type': undefined }, onUploadProgress: (event) => { if (event.total) onProgress?.(Math.round(event.loaded * 100 / event.total)); } });
    return data;
  },
  async setPrimary(id: number): Promise<ResumeDetail> {
    const { data } = await api.post<ResumeDetail>(`/api/resumes/${id}/primary`);
    return data;
  },
  async delete(id: number): Promise<void> {
    await api.delete(`/api/resumes/${id}`);
  },
  async analyze(id: number, request: ResumeAnalysisRequest): Promise<ResumeAnalysis> {
    const { data } = await api.post<ResumeAnalysis>(`/api/resumes/${id}/analysis`, request);
    return data;
  },
  async analysisHistory(id: number): Promise<ResumeAnalysis[]> {
    const { data } = await api.get<ResumeAnalysis[]>(`/api/resumes/${id}/analysis`);
    return data;
  },
};
