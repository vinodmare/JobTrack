import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { interviewPreparationService } from '../api/interviewPreparation';
import type { InterviewPreparation } from '../api/types';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

export function InterviewPreparationPage() {
  const applicationId = Number(useParams().id);
  const client = useQueryClient();
  const toast = useToast();
  const history = useQuery({ queryKey: ['interview-prep', applicationId], queryFn: () => interviewPreparationService.history(applicationId), enabled: Number.isSafeInteger(applicationId) && applicationId > 0 });
  const [active, setActive] = useState<InterviewPreparation | null>(null);
  const [sessionId, setSessionId] = useState<number | null>(null);
  const [answers, setAnswers] = useState<Record<number, string>>({});
  const session = useQuery({ queryKey: ['mock-session', sessionId], queryFn: () => interviewPreparationService.session(sessionId!), enabled: sessionId !== null });
  const prepare = useMutation({ mutationFn: () => interviewPreparationService.prepare(applicationId), onSuccess: async (value) => { setActive(value); await client.invalidateQueries({ queryKey: ['interview-prep', applicationId] }); toast.success(value.cached ? 'Loaded saved interview preparation' : 'Interview preparation ready'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not prepare for this interview')) });
  const start = useMutation({ mutationFn: interviewPreparationService.start, onSuccess: (value) => { setSessionId(value.id); setAnswers({}); toast.success('Mock interview started'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not start the mock interview')) });
  const answer = useMutation({ mutationFn: ({ index, text }: { index: number; text: string }) => interviewPreparationService.answer(sessionId!, index, text), onSuccess: async (value) => { await client.invalidateQueries({ queryKey: ['mock-session', sessionId] }); toast.success(value.status === 'COMPLETED' ? `Mock interview complete · ${value.totalScore}/100` : 'Answer scored'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not score this answer')) });
  useDocumentTitle('Interview preparation');

  if (!Number.isSafeInteger(applicationId) || applicationId <= 0) return <ErrorState message="Application not found" />;
  if (history.isPending) return <Loading label="Loading interview preparation…" />;
  if (history.isError) return <ErrorState message={getErrorMessage(history.error, 'Could not load interview preparation')} onRetry={() => void history.refetch()} />;
  const selected = active ?? history.data[0] ?? null;
  return <>
    <p><Link to={`/applications/${applicationId}`}>← Back to application</Link></p>
    <div className="page-head"><div><h1>Interview preparation</h1><p className="subtitle">Practice with questions grounded in your primary resume and the discovered job description when available.</p></div></div>
    <section className="card"><p>Resume and job text are treated as untrusted input. Contact details are removed before any configured AI provider receives them. Without an AI key, a demo question set is used.</p>
      <button className="btn btn-primary" type="button" onClick={() => prepare.mutate()} disabled={prepare.isPending}>{prepare.isPending ? 'Preparing…' : 'Prepare for this interview'}</button>
      {history.data.length > 0 && <label className="field">Previous preparation <select aria-label="Previous preparation" value={selected?.id ?? ''} onChange={(e) => setActive(history.data.find((item) => item.id === Number(e.target.value)) ?? null)}>{history.data.map((item) => <option key={item.id} value={item.id}>{new Date(item.createdAt).toLocaleString()}{item.cached ? ' · saved' : ''}</option>)}</select></label>}
    </section>
    {!selected ? <section className="card"><h2>No preparation yet</h2><p>Create a question set to start practicing.</p></section> : <>
      <section className="analysis-grid"><section className="card"><h2>Company and role talking points</h2><ul>{selected.report.companyTalkingPoints.map((item, index) => <li key={index}>{item}</li>)}</ul></section><section className="card"><h2>Questions to ask</h2><ul>{selected.report.questionsToAsk.map((item, index) => <li key={index}>{item}</li>)}</ul></section></section>
      <section className="card"><div className="section-head"><h2>Practice questions</h2><button className="btn btn-primary" type="button" onClick={() => start.mutate(selected.id)} disabled={start.isPending}>{start.isPending ? 'Starting…' : 'Start mock interview'}</button></div>
        <ol>{selected.report.questions.map((question, index) => <li key={`${question.category}-${index}`} className="prep-question"><h3>{question.category}: {question.question}</h3><details><summary>Review a sample answer and rubric</summary><p>{question.sampleAnswer}</p><p className="small muted">Resume evidence: {question.resumeEvidence}</p><ul>{question.rubric.map((item) => <li key={item}>{item}</li>)}</ul></details>
          {sessionId !== null && <div className="prep-answer"><label htmlFor={`answer-${index}`}>Your answer</label><textarea id={`answer-${index}`} rows={4} maxLength={4000} value={answers[index] ?? session.data?.answers.find((item) => item.questionIndex === index)?.answer ?? ''} onChange={(e) => setAnswers({ ...answers, [index]: e.target.value })} />
            <button className="btn" type="button" disabled={answer.isPending || !answers[index]?.trim() || session.data?.status === 'COMPLETED'} onClick={() => answer.mutate({ index, text: answers[index] })}>Submit answer</button>
            {session.data?.answers.find((item) => item.questionIndex === index) && <div role="status"><strong>Score: {session.data.answers.find((item) => item.questionIndex === index)!.score}/100</strong><p>{session.data.answers.find((item) => item.questionIndex === index)!.feedback.feedback}</p></div>}
          </div>}
        </li>)}</ol>
        {session.isError && <ErrorState message={getErrorMessage(session.error, 'Could not load mock interview')} onRetry={() => void session.refetch()} />}
        {session.data?.status === 'COMPLETED' && <p role="status"><strong>Session complete: {session.data.totalScore}/100</strong></p>}
      </section>
      <p className="small muted">Prompt: {selected.promptVersion} · Model: {selected.model} · Tokens: {selected.inputTokens} in / {selected.outputTokens} out</p>
    </>}
  </>;
}
