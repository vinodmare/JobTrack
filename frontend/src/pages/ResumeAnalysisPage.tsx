import { useState } from 'react';
import { Link, useLocation, useParams } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { applicationService } from '../api/applications';
import { resumeService } from '../api/resumes';
import type { ResumeAnalysis } from '../api/types';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

function ScoreTrend({ reports }: { reports: ResumeAnalysis[] }) {
  const ordered = [...reports].reverse().slice(-8);
  if (ordered.length < 2) return <p>Run another analysis later to see your score trend.</p>;
  const points = ordered.map((report, index) => `${20 + index * (260 / (ordered.length - 1))},${110 - report.overallScore}`).join(' ');
  return <div className="score-trend">
    <svg viewBox="0 0 300 130" role="img" aria-label={`Score trend from ${ordered[0].overallScore} to ${ordered.at(-1)!.overallScore} out of 100`}>
      <title>Resume score trend</title>
      <line x1="20" y1="10" x2="20" y2="110" className="trend-axis" />
      <line x1="20" y1="110" x2="280" y2="110" className="trend-axis" />
      <polyline points={points} className="trend-line" />
      {ordered.map((report, index) => {
        const x = 20 + index * (260 / (ordered.length - 1));
        const y = 110 - report.overallScore;
        return <circle key={report.id} cx={x} cy={y} r="4" className="trend-point"><title>{report.overallScore} points</title></circle>;
      })}
    </svg>
    <ol aria-label="Analysis score history" className="trend-history">
      {ordered.map((report) => <li key={report.id}>{new Date(report.createdAt).toLocaleDateString()}: {report.overallScore}/100</li>)}
    </ol>
  </div>;
}

export function ResumeAnalysisPage() {
  const { id: idParam } = useParams();
  const resumeId = Number(idParam);
  const location = useLocation();
  const tailorState = location.state as { targetRole?: string; jobDescription?: string } | null;
  const queryClient = useQueryClient();
  const toast = useToast();
  const [targetRole, setTargetRole] = useState(() => tailorState?.targetRole ?? '');
  const [jobDescription, setJobDescription] = useState(() => tailorState?.jobDescription ?? '');
  const [applicationId, setApplicationId] = useState('');
  const [activeId, setActiveId] = useState<number | null>(null);
  const history = useQuery({ queryKey: ['resumes', resumeId, 'analysis'], queryFn: () => resumeService.analysisHistory(resumeId), enabled: Number.isSafeInteger(resumeId) && resumeId > 0 });
  const applications = useQuery({ queryKey: ['applications', 'resume-analysis-picker'], queryFn: () => applicationService.list({ page: 0, size: 100 }), staleTime: 60_000 });
  const analyze = useMutation({
    mutationFn: () => {
      const selectedApplication = applications.data?.content.find((application) => String(application.id) === applicationId);
      return resumeService.analyze(resumeId, { targetRole: targetRole.trim() || undefined, jobDescription: jobDescription.trim() || undefined,
        company: selectedApplication?.company, applyUrl: selectedApplication?.jobUrl ?? undefined });
    },
    onSuccess: async (report) => {
      setActiveId(report.id);
      await queryClient.invalidateQueries({ queryKey: ['resumes', resumeId, 'analysis'] });
      toast.success(report.cached ? 'Analysis loaded from cache' : 'Resume analysis complete');
    },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not analyze the resume')),
  });
  useDocumentTitle('Resume analysis');

  if (!Number.isSafeInteger(resumeId) || resumeId <= 0) {
    return <ErrorState message="Resume not found" onRetry={() => window.history.back()} />;
  }
  if (history.isPending) return <Loading label="Loading analysis history…" />;
  if (history.isError) return <ErrorState message={getErrorMessage(history.error, 'Could not load analysis history')} onRetry={() => void history.refetch()} />;
  const reports = history.data;
  const selected = reports.find((report) => report.id === activeId) ?? reports[0];

  return <>
    <div className="page-head">
      <div><p><Link to="/resumes">Resume library</Link></p><h1>Resume analysis</h1><p className="subtitle">Review your resume and track changes over time.</p></div>
    </div>
    <section className="card analysis-request" aria-label="Request an analysis">
      <label htmlFor="analysis-application">Use a saved application (optional)</label>
      <select id="analysis-application" value={applicationId} onChange={(event) => {
        const selectedApplication = applications.data?.content.find((application) => String(application.id) === event.target.value);
        setApplicationId(event.target.value);
        if (selectedApplication) {
          setTargetRole(selectedApplication.roleTitle);
          setJobDescription([`Company: ${selectedApplication.company}`, `Role: ${selectedApplication.roleTitle}`, selectedApplication.notes].filter(Boolean).join('\n'));
        }
      }}><option value="">Paste a job description below</option>{applications.data?.content.map((application) => <option key={application.id} value={application.id}>{application.company} · {application.roleTitle}</option>)}</select>
      <label htmlFor="analysis-role">Target role (optional)</label>
      <input id="analysis-role" value={targetRole} onChange={(event) => setTargetRole(event.target.value)} maxLength={160} placeholder="For example, Backend Engineer" />
      <label htmlFor="analysis-job">Job description (optional)</label>
      <textarea id="analysis-job" value={jobDescription} onChange={(event) => setJobDescription(event.target.value)} maxLength={8000} rows={5} placeholder="Paste the job description to tailor feedback." />
      <p className="subtitle">Local analysis reviews extracted text and optional job keywords without an API key. Scores are estimates based on text rules.</p>
      <button className="btn btn-primary" type="button" onClick={() => analyze.mutate()} disabled={analyze.isPending}>
        {analyze.isPending ? 'Analyzing…' : 'Analyze resume'}
      </button>
      {analyze.isError && <p role="alert">{getErrorMessage(analyze.error, 'Could not analyze the resume')}</p>}
    </section>

    {selected?.model.startsWith('jobtrack-local') && <p className="subtitle" role="status">Local text analysis · estimated scores</p>}

    {!selected ? <section className="card"><h2>No analysis yet</h2><p>Run an analysis to get an overall score, detailed feedback, and suggested rewrites.</p></section> : <>
      <section className="analysis-grid" aria-label="Resume report">
        <section className="card analysis-score-card">
          <h2>Overall score</h2>
          <div className="score-gauge" role="img" aria-label={`Overall resume score ${selected.overallScore} out of 100`} style={{ '--score': `${selected.overallScore}%` } as React.CSSProperties}>
            <span>{selected.overallScore}<small>/100</small></span>
          </div>
          {selected.targetRole && <p>Tailored for <strong>{selected.targetRole}</strong></p>}
          <p className="subtitle">{new Date(selected.createdAt).toLocaleString()}</p>
        </section>
        <section className="card">
          <h2>ATS compatibility · {selected.atsScore}/100</h2>
          <dl className="analysis-sub-scores">
            <dt>Impact</dt><dd>{selected.subScores.impact}/100</dd>
            <dt>Clarity</dt><dd>{selected.subScores.clarity}/100</dd>
            <dt>Keywords</dt><dd>{selected.subScores.keywords}/100</dd>
            <dt>Formatting / ATS</dt><dd>{selected.subScores.formattingAts}/100</dd>
            <dt>Structure</dt><dd>{selected.subScores.structure}/100</dd>
          </dl>
        </section>
      </section>

      <section className="card analysis-summary-card"><div><span className="card-eyebrow">EVIDENCE BASED REVIEW</span><h2>Executive summary</h2></div><p>{selected.summary}</p><div className="analysis-facts"><span>{selected.experienceYears === null ? 'Experience not stated' : `${selected.experienceYears} years estimated from resume`}</span>{selected.cached && <span>Cached analysis · no provider charge</span>}</div></section>

      <section className="card"><h2>Detected skills</h2>{selected.skillsDetected.length ? <ul className="resume-chips">{selected.skillsDetected.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p className="muted">No skills were confidently identified.</p>}</section>

      <section className="card"><h2>Section feedback</h2><dl className="analysis-sections"><dt>Summary</dt><dd>{selected.sectionFeedback.summary}</dd><dt>Experience</dt><dd>{selected.sectionFeedback.experience}</dd><dt>Education</dt><dd>{selected.sectionFeedback.education}</dd><dt>Skills</dt><dd>{selected.sectionFeedback.skills}</dd><dt>Projects</dt><dd>{selected.sectionFeedback.projects}</dd></dl></section>

      <section className="analysis-grid">
        <section className="card"><h2>Strengths</h2><ul>{selected.strengths.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></section>
        <section className="card"><h2>Areas to improve</h2><ul>{selected.weaknesses.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ul></section>
      </section>
      <section className="card"><h2>Action plan</h2>{selected.improvementSuggestions.length ? <ol className="analysis-improvement-list">{selected.improvementSuggestions.map((item, index) => <li key={`${index}-${item}`}>{item}</li>)}</ol> : <p>No additional improvements were suggested.</p>}</section>
      {selected.jobMatch && <section className="card job-match-report"><div><span className="card-eyebrow">TARGET ROLE FIT</span><h2>{selected.jobMatch.score}% job match</h2><p>{selected.jobMatch.verdict}</p></div><div className="analysis-grid"><div><h3>Matched skills</h3>{selected.jobMatch.matchedSkills.length ? <ul className="resume-chips">{selected.jobMatch.matchedSkills.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p>No direct matches found.</p>}</div><div><h3>Missing skills</h3>{selected.jobMatch.missingSkills.length ? <ul className="resume-chips">{selected.jobMatch.missingSkills.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p>No critical gaps found.</p>}</div></div></section>}

      <section className="card"><h2>Suggested rewrites</h2>
        {selected.suggestions.length ? selected.suggestions.map((suggestion, index) => <details className="analysis-suggestion" key={`${index}-${suggestion.originalBullet}`}>
          <summary>Rewrite suggestion {index + 1}</summary>
          <h3>Original bullet</h3><p>{suggestion.originalBullet}</p>
          <h3>Example rewrite</h3><p>{suggestion.rewrittenBullet}</p>
          <p className="subtitle">{suggestion.reason}</p>
        </details>) : <p>No rewrite suggestions in this report.</p>}
      </section>

      <section className="analysis-grid">
        <section className="card"><h2>Missing keywords</h2>{selected.missingKeywords.length ? <ul className="resume-chips">{selected.missingKeywords.map((item) => <li key={item}>{item}</li>)}</ul> : <p>No missing keywords identified.</p>}</section>
        <section className="card"><h2>Score trend</h2><ScoreTrend reports={reports} /></section>
      </section>
      <section className="card"><h2>Analysis history</h2>
        <ol className="analysis-history">{reports.map((report) => <li key={report.id}>
          <button className="btn" type="button" onClick={() => setActiveId(report.id)} aria-pressed={report.id === selected.id}>
            {new Date(report.createdAt).toLocaleString()} — {report.overallScore}/100{report.cached ? ' (cached)' : ''}
          </button>
        </li>)}</ol>
        <p className="subtitle">Model: {selected.model} · Prompt: {selected.promptVersion} · Tokens: {selected.inputTokens} in / {selected.outputTokens} out · {selected.latencyMs} ms</p>
      </section>
    </>}
  </>;
}
