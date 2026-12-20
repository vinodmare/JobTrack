import { api } from './client';
import type { InterviewPreparation, MockInterviewSession } from './types';

export const interviewPreparationService = {
  history: (applicationId: number) => api.get<InterviewPreparation[]>(`/api/applications/${applicationId}/interview-prep`).then((r) => r.data),
  prepare: (applicationId: number) => api.post<InterviewPreparation>(`/api/applications/${applicationId}/interview-prep`).then((r) => r.data),
  start: (preparationId: number) => api.post<MockInterviewSession>(`/api/interview-prep/${preparationId}/sessions`).then((r) => r.data),
  session: (sessionId: number) => api.get<MockInterviewSession>(`/api/interview-prep/sessions/${sessionId}`).then((r) => r.data),
  answer: (sessionId: number, questionIndex: number, answer: string) => api.post<MockInterviewSession>(`/api/interview-prep/sessions/${sessionId}/answers`, { questionIndex, answer }).then((r) => r.data),
};
