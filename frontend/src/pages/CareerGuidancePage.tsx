import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { careerGuidanceService } from '../api/careerGuidance';
import { resumeService } from '../api/resumes';
import type { CareerGuidanceResponse } from '../api/types';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

export function CareerGuidancePage() {
  useDocumentTitle('Career guidance');
  const client = useQueryClient();
  const toast = useToast();
  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumeService.list });
  const primary = resumes.data?.find((resume) => resume.primary);
  const history = useQuery({ queryKey: ['career-guidance', 'history', primary?.id], queryFn: () => careerGuidanceService.history(primary!.id), enabled: Boolean(primary) });
  const [role, setRole] = useState('');
  const [jobDescription, setJobDescription] = useState('');
  const [selected, setSelected] = useState<CareerGuidanceResponse | null>(null);
  const generate = useMutation({
    mutationFn: () => careerGuidanceService.generate(primary!.id, role.trim(), jobDescription),
    onSuccess: async (response) => {
      setSelected(response);
      await client.invalidateQueries({ queryKey: ['career-guidance', 'history', primary?.id] });
      toast.success(response.demoMode ? 'Demo plan loaded' : 'Career plan generated');
    },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not generate career guidance')),
  });

  if (resumes.isPending) return <Loading label="Preparing career guidance…" />;
  if (resumes.isError) return <ErrorState message={getErrorMessage(resumes.error, 'Could not load your resume library')} onRetry={() => void resumes.refetch()} />;
  return <>
    <div className="page-head"><div><span className="eyebrow">YOUR NEXT MOVE</span><h1>Career guidance</h1><p className="subtitle">Build a focused, evidence-based plan from your resume and a target role.</p></div></div>
    {!primary ? <section className="card"><h2>Choose a primary resume first</h2><p>Career guidance uses the resume you selected as primary.</p><Link to="/resumes" className="btn btn-primary">Open resume library</Link></section> : <>
      <form className="card form-grid career-guidance-form" onSubmit={(event) => { event.preventDefault(); generate.mutate(); }}>
        <div className="field"><label htmlFor="career-role">Target role</label><input id="career-role" required minLength={2} maxLength={160} value={role} onChange={(event) => setRole(event.target.value)} placeholder="e.g. Java Backend Engineer" /></div>
        <div className="field"><label htmlFor="career-jd">Job description <span className="muted">(optional)</span></label><textarea id="career-jd" rows={6} maxLength={8000} value={jobDescription} onChange={(event) => setJobDescription(event.target.value)} placeholder="Paste a job description to prioritize the guidance for a specific opening." /></div>
        <p className="small muted">Contact details are removed from resume text before sending. The model is instructed to use evidence from your resume and never invent experience.</p>
        <button className="btn btn-primary" disabled={generate.isPending || role.trim().length < 2}>{generate.isPending ? 'Building your plan…' : 'Generate career plan'}</button>
      </form>
      {generate.isPending && <Loading label="Building your career plan…" />}
      {generate.isError && <ErrorState message={getErrorMessage(generate.error, 'Could not generate career guidance')} onRetry={() => generate.mutate()} />}
      {history.isError && <ErrorState message={getErrorMessage(history.error, 'Could not load career plan history')} onRetry={() => void history.refetch()} />}
      {history.isSuccess && history.data.length > 0 && <section aria-labelledby="career-history-heading"><div className="section-head"><h2 id="career-history-heading">Previous plans</h2></div>
        <div className="row-actions">{history.data.map((item) => <button className="btn" type="button" key={item.id} aria-pressed={selected?.id === item.id} onClick={() => { setSelected(item); setRole(item.targetRole); }}>{item.targetRole} · {new Date(item.createdAt).toLocaleDateString()}</button>)}</div>
      </section>}
      {selected && <section className="career-guidance-report" aria-labelledby="career-report-heading">
        <div className="card"><div className="section-head"><div><span className="eyebrow">CAREER PLAN · {selected.targetRole}</span><h2 id="career-report-heading">Your next steps</h2></div><span className="badge">{selected.demoMode ? 'Demo sample' : selected.cached ? 'Saved result' : 'AI generated'}</span></div>
          {selected.demoMode && <div className="alert" role="status">This is an offline demo response and does not provide a personalized career plan.</div>}
          <p className="career-summary">{selected.report.careerSummary}</p>
          <h3>Priority actions</h3><ol className="career-action-list">{selected.report.nextActions.map((action, index) => <li key={`${index}-${action.title}`}><article className="card"><span className="card-eyebrow">{action.timeframe}</span><h4>{action.title}</h4><p>{action.action}</p><p className="small"><strong>Why:</strong> {action.reason}</p><p className="small muted"><strong>Resume evidence:</strong> {action.resumeEvidence}</p></article></li>)}</ol>
          {selected.report.skillRoadmap.length > 0 && <><h3>Skill roadmap</h3><div className="job-list">{selected.report.skillRoadmap.map((skill) => <article className="card" key={skill.skill}><h4>{skill.skill}</h4><p>{skill.reason}</p><p className="small muted">Practice: {skill.practice}</p></article>)}</div></>}
          <div className="career-plan-columns"><div><h3>Application strategy</h3><ul>{selected.report.applicationStrategy.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></div><div><h3>Interview preparation</h3><ul>{selected.report.interviewPlan.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></div></div>
          {selected.report.questionsToReflectOn.length > 0 && <><h3>Questions to reflect on</h3><ul>{selected.report.questionsToReflectOn.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></>}
          <p className="small muted">{selected.model} · {new Date(selected.createdAt).toLocaleString()}</p>
        </div>
      </section>}
    </>}
  </>;
}
