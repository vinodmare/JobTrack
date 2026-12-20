import { useState } from 'react';
import { Link } from 'react-router-dom';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { matchingService } from '../api/matching';
import { resumeService } from '../api/resumes';
import type { ExperienceLevelPreference, RecommendationFrequency, RemotePreference } from '../api/types';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useDocumentTitle } from '../lib';

export function MatchesPage() {
  useDocumentTitle('Job matches');
  const queryClient = useQueryClient();
  const toast = useToast();
  const preferences = useQuery({ queryKey: ['matches', 'preferences'], queryFn: matchingService.preferences });
  const matches = useQuery({ queryKey: ['matches'], queryFn: matchingService.list });
  const recommendationHistory = useQuery({ queryKey: ['matches', 'recommendations'], queryFn: matchingService.recommendations });
  const resumes = useQuery({ queryKey: ['resumes'], queryFn: resumeService.list });
  const primary = resumes.data?.find((resume) => resume.primary);
  const [location, setLocation] = useState<string | null>(null);
  const [remote, setRemote] = useState<RemotePreference | null>(null);
  const [salary, setSalary] = useState<string | null>(null);
  const [roles, setRoles] = useState<string | null>(null);
  const [skills, setSkills] = useState<string | null>(null);
  const [experience, setExperience] = useState<ExperienceLevelPreference | null>(null);
  const [minimumScore, setMinimumScore] = useState<string | null>(null);
  const [frequency, setFrequency] = useState<RecommendationFrequency | null>(null);
  const update = useMutation({
    mutationFn: matchingService.updatePreferences,
    onSuccess: async () => { await Promise.all([queryClient.invalidateQueries({ queryKey: ['matches'] }), queryClient.invalidateQueries({ queryKey: ['matches', 'preferences'] })]); toast.success('Matching preferences saved'); },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not save matching preferences')),
  });

  if (preferences.isPending || resumes.isPending) return <Loading label="Preparing your matches…" />;
  if (preferences.isError || resumes.isError) return <ErrorState message={getErrorMessage(preferences.error ?? resumes.error, 'Could not load matching setup')} onRetry={() => { void preferences.refetch(); void resumes.refetch(); }} />;
  const current = preferences.data;
  const selectedLocation = location ?? current.preferredLocation ?? '';
  const selectedRemote = remote ?? current.remotePreference;
  const selectedSalary = salary ?? (current.minSalary?.toString() ?? '');
  const selectedRoles = roles ?? current.preferredRoles.join(', ');
  const selectedSkills = skills ?? current.preferredSkills.join(', ');
  const selectedExperience = experience ?? current.experienceLevel;
  const selectedMinimumScore = minimumScore ?? String(current.minimumMatchScore);
  const selectedFrequency = frequency ?? current.recommendationFrequency;
  const parseList = (value: string) => value.split(',').map((item) => item.trim()).filter(Boolean);
  return <>
    <div className="page-head"><div><h1>Job matches</h1><p className="subtitle">A transparent score from skills, experience, location, and salary fit.</p></div></div>
    <form className="card filters" aria-label="Matching preferences" onSubmit={(event) => {
      event.preventDefault();
      update.mutate({ preferredLocation: selectedLocation.trim() || null, remotePreference: selectedRemote,
        minSalary: selectedSalary.trim() ? Number(selectedSalary) : null, preferredRoles: parseList(selectedRoles),
        preferredSkills: parseList(selectedSkills), experienceLevel: selectedExperience,
        minimumMatchScore: selectedMinimumScore.trim() ? Number(selectedMinimumScore) : 75,
        recommendationFrequency: selectedFrequency });
    }}>
      <h2>What are you looking for?</h2>
      <div className="field"><label htmlFor="match-location">Preferred location</label><input id="match-location" value={selectedLocation} onChange={(event) => setLocation(event.target.value)} maxLength={150} placeholder="Any location" /></div>
      <div className="field"><label htmlFor="match-remote">Work type</label><select id="match-remote" value={selectedRemote} onChange={(event) => setRemote(event.target.value as RemotePreference)}><option value="ANY">Any</option><option value="REMOTE_ONLY">Remote only</option><option value="ONSITE_ONLY">On-site / hybrid</option></select></div>
      <div className="field"><label htmlFor="match-salary">Minimum annual salary (listing currency)</label><input id="match-salary" type="number" min="0" value={selectedSalary} onChange={(event) => setSalary(event.target.value)} placeholder="No minimum" /></div>
      <h3>Job recommendation preferences</h3>
      <p className="small muted">Separate multiple roles or skills with commas. These preferences will guide scheduled recommendations.</p>
      <div className="field"><label htmlFor="match-roles">Preferred job roles</label><textarea id="match-roles" value={selectedRoles} onChange={(event) => setRoles(event.target.value)} maxLength={1000} rows={2} placeholder="Java Developer, Spring Boot Developer" /></div>
      <div className="field"><label htmlFor="match-skills">Preferred skills</label><textarea id="match-skills" value={selectedSkills} onChange={(event) => setSkills(event.target.value)} maxLength={1200} rows={2} placeholder="Java, SQL, Spring Boot" /></div>
      <div className="field"><label htmlFor="match-experience">Experience level</label><select id="match-experience" value={selectedExperience} onChange={(event) => setExperience(event.target.value as ExperienceLevelPreference)}><option value="ANY">Any level</option><option value="ENTRY_LEVEL">Entry level</option><option value="UNDER_3_YEARS">Under 3 years</option><option value="OVER_3_YEARS">3+ years</option></select></div>
      <div className="field"><label htmlFor="match-threshold">Minimum recommendation match (%)</label><input id="match-threshold" type="number" min="0" max="100" value={selectedMinimumScore} onChange={(event) => setMinimumScore(event.target.value)} /></div>
      <div className="field"><label htmlFor="match-frequency">Recommendation email frequency</label><select id="match-frequency" value={selectedFrequency} onChange={(event) => setFrequency(event.target.value as RecommendationFrequency)}><option value="NEVER">Off</option><option value="DAILY">Daily</option><option value="WEEKLY">Weekly</option></select></div>
      <button className="btn btn-primary" type="submit" disabled={update.isPending}>{update.isPending ? 'Saving…' : 'Save preferences'}</button>
    </form>
    <section aria-labelledby="recommendation-history-heading">
      <div className="section-head"><div><h2 id="recommendation-history-heading">Email recommendations</h2><p className="small muted">Recent jobs sent through your selected daily or weekly digest.</p></div></div>
      {recommendationHistory.isPending && <Loading label="Loading recommendation history…" />}
      {recommendationHistory.isError && <ErrorState message={getErrorMessage(recommendationHistory.error, 'Could not load recommendation history')} onRetry={() => void recommendationHistory.refetch()} />}
      {recommendationHistory.isSuccess && recommendationHistory.data.length === 0 && <p className="card muted small">No recommendation emails yet. Set a daily or weekly frequency above and turn on email delivery in your environment.</p>}
      {recommendationHistory.isSuccess && recommendationHistory.data.length > 0 && <div className="job-list">{recommendationHistory.data.map((item) => <article className="card job-card" key={item.id}>
        <div className="job-card-head"><div><h3><a href={item.url} target="_blank" rel="noreferrer">{item.title}</a></h3><p className="job-company">{item.company} · {item.location || 'Location not listed'}</p></div><span className="badge">{item.matchScore}% match</span></div>
        <p className="small muted">{item.frequency.toLowerCase()} recommendation · {item.deliveryStatus?.toLowerCase() ?? 'queued'} · {new Date(item.queuedAt).toLocaleString()}</p>
      </article>)}</div>}
    </section>
    {!primary ? <section className="card"><h2>Upload a resume to calculate your matches</h2><p>The matcher reads the skills and experience summary from your primary resume.</p><Link className="btn btn-primary" to="/resumes">Open resume library</Link></section> : <>
      <section aria-labelledby="matches-heading"><div className="section-head"><h2 id="matches-heading">Ranked jobs</h2>{matches.data && <span className="muted">{matches.data.length} results</span>}</div>
        {matches.isPending && <Loading label="Scoring jobs…" />}
        {matches.isError && <ErrorState message={getErrorMessage(matches.error, 'Could not calculate matches')} onRetry={() => void matches.refetch()} />}
        {matches.isSuccess && matches.data.length === 0 && <section className="card"><h3>No active job listings yet</h3><p>Turn on a legal public feed under <Link to="/discover">Discover jobs</Link>, then return here.</p></section>}
        {matches.isSuccess && <div className="job-list">{matches.data.map((match) => <article className="card job-card" key={match.id}>
          <div className="job-card-head"><div><h3><a href={match.job.url} target="_blank" rel="noreferrer">{match.job.title}</a></h3><p className="job-company">{match.job.company} · {match.job.location || 'Location not listed'}</p></div><span className="badge" aria-label={`Match score ${match.score} percent`}>{match.score}% match</span></div>
          <p>{match.explanation}</p>
          <dl className="analysis-sub-scores"><dt>Skills ({match.breakdown.skillsWeight}%)</dt><dd>{match.breakdown.skills}/100</dd><dt>Experience ({match.breakdown.seniorityWeight}%)</dt><dd>{match.breakdown.seniority}/100</dd><dt>Location ({match.breakdown.locationWeight}%)</dt><dd>{match.breakdown.location}/100</dd><dt>Salary ({match.breakdown.salaryWeight}%)</dt><dd>{match.breakdown.salary}/100</dd></dl>
          <div><h4>Matched skills</h4>{match.matchedSkills.length ? <ul className="resume-chips">{match.matchedSkills.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p className="muted">No matching taxonomy skills found.</p>}</div>
          <div><h4>Skills to review</h4>{match.missingSkills.length ? <ul className="resume-chips">{match.missingSkills.map((skill) => <li key={skill}>{skill}</li>)}</ul> : <p className="muted">No detected skill gaps.</p>}</div>
          <p><Link className="btn btn-primary" to={`/resumes/${primary.id}/analysis`} state={{ targetRole: match.job.title, jobDescription: match.job.description }}>Tailor my resume</Link></p>
          <p className="small muted">Source: {match.job.sourceName} · score updated {new Date(match.computedAt).toLocaleString()}</p>
        </article>)}</div>}
      </section>
    </>}
  </>;
}
