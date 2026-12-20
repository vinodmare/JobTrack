import { useQuery } from '@tanstack/react-query';
import { getErrorMessage } from '../api/client';
import { analyticsService } from '../api/analytics';
import { FunnelBars, TrendChart } from '../components/Charts';
import { ErrorState, Loading } from '../components/StateViews';
import { useDocumentTitle } from '../lib';

export function AnalyticsPage() {
  useDocumentTitle('Analytics');
  const analytics = useQuery({ queryKey: ['analytics'], queryFn: analyticsService.dashboard });
  if (analytics.isPending) return <Loading label="Loading analytics…" />;
  if (analytics.isError) return <ErrorState message={getErrorMessage(analytics.error, 'Could not load analytics')} onRetry={() => void analytics.refetch()} />;
  const data = analytics.data;
  const funnel = [
    { label: 'Applied', value: data.funnel.applied, color: 'var(--status-applied)' },
    { label: 'Screening', value: data.funnel.screening, color: 'var(--status-screening)' },
    { label: 'Interview', value: data.funnel.interview, color: 'var(--status-interview)' },
    { label: 'Offer', value: data.funnel.offers, color: 'var(--status-offer)' },
  ];
  const weekly = data.weeklyVelocity.map((point) => ({
    label: new Date(`${point.weekStart}T00:00:00`).toLocaleDateString(undefined, { month: 'short', day: 'numeric' }),
    value: point.applications,
  }));
  return <>
    <div className="page-head"><div><h1>Analytics</h1><p className="subtitle">Your application funnel, follow-through, source results, weekly pace, and resume skill gaps.</p></div></div>
    <section className="analysis-grid" aria-label="Application funnel summary">
      <article className="card"><h2>Applications sent</h2><p className="analytics-stat">{data.funnel.applied}</p></article>
      <article className="card"><h2>Response rate</h2><p className="analytics-stat">{data.funnel.responseRatePercent}%</p></article>
      <article className="card"><h2>Interviews</h2><p className="analytics-stat">{data.funnel.interview}</p></article>
      <article className="card"><h2>Offers</h2><p className="analytics-stat">{data.funnel.offers}</p></article>
    </section>
    <section className="analysis-grid">
      <section className="card analytics-chart-card" aria-label="Application conversion funnel"><h2>Conversion funnel</h2><FunnelBars rows={funnel} /></section>
      <section className="card analytics-chart-card" aria-label="Weekly application velocity"><h2>Weekly application pace</h2>{weekly.length ? <TrendChart points={weekly} label={`Applications created by week: ${weekly.map((point) => `${point.label}: ${point.value}`).join(', ')}`} /> : <p className="muted">Weekly application history will appear as you track your search.</p>}</section>
    </section>
    <section className="analysis-grid">
      <section className="card"><h2>Source effectiveness</h2>{data.sourceEffectiveness.length ? <div className="table-scroll"><table><thead><tr><th>Source</th><th>Applications</th><th>Responses</th><th>Offers</th><th>Response rate</th></tr></thead><tbody>{data.sourceEffectiveness.map((source) => <tr key={source.source}><th scope="row">{source.source}</th><td>{source.applications}</td><td>{source.responses}</td><td>{source.offers}</td><td>{source.responseRatePercent}%</td></tr>)}</tbody></table></div> : <p className="muted">Add applications to compare sources.</p>}</section>
      <section className="card"><h2>Time in status</h2>{data.timeInStage.length ? <dl className="analysis-sub-scores">{data.timeInStage.map((stage) => <><dt key={`${stage.status}-label`}>{stage.status}</dt><dd key={`${stage.status}-value`}>{stage.averageDays} days · {stage.sampleCount} periods</dd></>)}</dl> : <p className="muted">Status history will populate this chart as you track applications.</p>}</section>
    </section>
    <section className="card"><h2>Skills to build</h2>{data.skillGaps.length ? <ul className="resume-chips">{data.skillGaps.map((gap) => <li key={gap.skill}>{gap.skill} · {gap.mentions} listings</li>)}</ul> : <p className="muted">Upload a resume and calculate job matches to see recurring skill gaps.</p>}</section>
    <p className="small muted">Updated {new Date(data.generatedAt).toLocaleString()}</p>
  </>;
}
