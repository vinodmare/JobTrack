import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useState, type CSSProperties } from 'react';
import { Link } from 'react-router-dom';
import { analyticsService } from '../api/analytics';
import { applicationService, interviewService } from '../api/applications';
import { getErrorMessage } from '../api/client';
import { STATUSES, type Application, type ApplicationStatus } from '../api/types';
import { FunnelBars, MiniSparkline, TrendChart } from '../components/Charts';
import { ErrorState, Loading } from '../components/StateViews';
import { useToast } from '../components/Toast';
import { useAuth } from '../auth/AuthContext';
import { formatDate, statusLabel, useDocumentTitle } from '../lib';

const BOARD_LIMIT = 100;
const STATUS_COLORS: Record<ApplicationStatus, string> = {
  WISHLIST: '#8b97a8', APPLIED: '#3974e8', SCREENING: '#d48b17', INTERVIEW: '#8a62d7',
  OFFER: '#148763', REJECTED: '#d55252', WITHDRAWN: '#687487',
};

function initials(company: string) {
  return company.split(/\s+/).filter(Boolean).slice(0, 2).map((word) => word[0]?.toUpperCase()).join('') || '?';
}

function companyHue(company: string) {
  return [...company].reduce((hash, char) => ((hash << 5) - hash + char.charCodeAt(0)) | 0, 0) >>> 0;
}

function followUpStatus(value: string) {
  const due = new Date(`${value}T00:00:00`);
  const today = new Date(); today.setHours(0, 0, 0, 0);
  const days = Math.round((due.getTime() - today.getTime()) / 86_400_000);
  if (days < 0) return { label: `${Math.abs(days)}d overdue`, overdue: true };
  if (days === 0) return { label: 'Due today', overdue: false };
  if (days === 1) return { label: 'Due tomorrow', overdue: false };
  return { label: `Follow up ${formatDate(value)}`, overdue: false };
}

function greeting(hour: number) {
  if (hour < 12) return 'Good morning';
  if (hour < 17) return 'Good afternoon';
  return 'Good evening';
}

function EmptyBoardIllustration() {
  return <svg className="empty-board-illustration" viewBox="0 0 64 48" aria-hidden="true"><rect x="5" y="5" width="54" height="38" rx="8" fill="none" stroke="currentColor" strokeWidth="2" strokeDasharray="4 4" /><path d="M20 25h24M32 15v20" stroke="currentColor" strokeWidth="2" strokeLinecap="round" /></svg>;
}

export function DashboardPage() {
  useDocumentTitle('Dashboard');
  const queryClient = useQueryClient();
  const toast = useToast();
  const { user } = useAuth();
  const [draggedId, setDraggedId] = useState<number | null>(null);

  const stats = useQuery({ queryKey: ['stats'], queryFn: applicationService.stats });
  const board = useQuery({ queryKey: ['applications', 'board'], queryFn: () => applicationService.list({ size: BOARD_LIMIT, sort: 'updatedAt,desc' }) });
  const analytics = useQuery({ queryKey: ['analytics'], queryFn: analyticsService.dashboard, staleTime: 60_000 });
  const interviews = useQuery({ queryKey: ['upcoming-interviews'], queryFn: interviewService.upcoming, staleTime: 60_000 });

  const move = useMutation({
    mutationFn: ({ id, status }: { id: number; status: ApplicationStatus; company: string }) => applicationService.changeStatus(id, status),
    onSuccess: (_data, vars) => {
      toast.success(`Moved ${vars.company} to ${statusLabel(vars.status)}`);
      void queryClient.invalidateQueries({ queryKey: ['applications'] });
      void queryClient.invalidateQueries({ queryKey: ['stats'] });
      void queryClient.invalidateQueries({ queryKey: ['analytics'] });
    },
    onError: (error) => toast.error(getErrorMessage(error, 'Could not change the status')),
  });

  if (stats.isPending || board.isPending) return <Loading label="Loading your dashboard…" />;
  if (stats.isError || board.isError) return <ErrorState message={getErrorMessage(stats.error ?? board.error, 'Could not load the dashboard')} onRetry={() => { void stats.refetch(); void board.refetch(); }} />;

  const applications = board.data.content;
  const byStatus = (status: ApplicationStatus): Application[] => applications.filter((application) => application.status === status);
  const weekly = analytics.data?.weeklyVelocity.slice(-8).map((point) => ({
    label: new Date(`${point.weekStart}T00:00:00`).toLocaleDateString(undefined, { month: 'short', day: 'numeric' }),
    value: point.applications,
  })) ?? [];
  const followUps = applications.filter((application) => application.nextFollowUpDate)
    .sort((a, b) => String(a.nextFollowUpDate).localeCompare(String(b.nextFollowUpDate))).slice(0, 5);
  const now = new Date();
  const dayLabel = now.toLocaleDateString(undefined, { weekday: 'long', month: 'long', day: 'numeric' });
  const activeCount = (stats.data.byStatus.WISHLIST ?? 0) + (stats.data.byStatus.APPLIED ?? 0) + (stats.data.byStatus.SCREENING ?? 0) + (stats.data.byStatus.INTERVIEW ?? 0);

  return <div className="dashboard-page">
    <header className="dashboard-welcome">
      <div><h1 className="visually-hidden">Dashboard</h1><span className="dashboard-date">{dayLabel}</span><p className="dashboard-greeting">{greeting(now.getHours())}{user?.name ? `, ${user.name.split(/\s+/)[0]}` : ''}</p><p>Here’s a clear view of your job search and what to do next.</p></div>
      <Link to="/applications/new" className="btn btn-primary dashboard-add"><span aria-hidden="true">＋</span> Add application</Link>
    </header>

    {stats.data.total === 0 && <section className="dashboard-empty card" aria-labelledby="empty-dashboard-heading"><span className="empty-kicker">YOUR NEXT CHAPTER</span><h2 id="empty-dashboard-heading">No applications yet</h2><p>Start tracking your job search. Add a role to build your pipeline and keep every next step in one place.</p><Link to="/applications/new" className="btn btn-primary">Add your first application</Link></section>}

    <section aria-label="Application summary" className="stat-grid dashboard-stat-grid">
      <article className="stat-card stat-total dashboard-stat-card"><div className="stat-card-top"><span className="stat-label">Total applications</span><span className="stat-icon">✳</span></div><strong className="stat-number">{stats.data.total}</strong><div className="stat-foot"><span>{activeCount} active in your pipeline</span><MiniSparkline values={weekly.map((point) => point.value)} label={`Weekly application pace: ${weekly.map((point) => point.value).join(', ') || 'No data yet'}`} /></div></article>
      {STATUSES.map((status) => {
        const count = stats.data.byStatus[status] ?? 0;
        const share = stats.data.total ? Math.round(count * 100 / stats.data.total) : 0;
        return <Link key={status} to={`/applications?status=${status}`} className={`stat-card stat-${status.toLowerCase()} dashboard-stat-card`} style={{ '--status-accent': STATUS_COLORS[status] } as CSSProperties}>
          <div className="stat-card-top"><span className="stat-label">{statusLabel(status)}</span><span className="stat-dot" aria-hidden="true" /></div><strong className="stat-number">{count}</strong><div className="stat-foot"><span>{share}% of your pipeline</span><span className="stat-share-track"><span style={{ width: `${share}%` }} /></span></div>
        </Link>;
      })}
    </section>

    <section className="dashboard-insights-grid" aria-label="Search insights">
      <article className="card dashboard-chart-card"><div className="section-head"><div><span className="card-eyebrow">ACTIVITY</span><h2>Application pace</h2></div><Link to="/analytics" className="subtle-link">View analytics <span aria-hidden="true">→</span></Link></div>
        {analytics.isSuccess && weekly.length ? <><TrendChart points={weekly} label={`Applications created by week: ${weekly.map((point) => `${point.label}: ${point.value}`).join(', ')}`} /><div className="chart-summary"><strong>{weekly.at(-1)?.value ?? 0}</strong><span>applications in the latest tracked week</span></div></> : analytics.isError ? <p className="muted">Activity chart is temporarily unavailable.</p> : <div className="chart-placeholder"><span className="chart-placeholder-icon">↗</span><strong>Weekly activity will appear here</strong><span>Keep tracking applications to build your trend.</span></div>}
      </article>
      <article className="card dashboard-chart-card"><div className="section-head"><div><span className="card-eyebrow">CONVERSION</span><h2>Pipeline funnel</h2></div><Link to="/analytics" className="subtle-link">Full report <span aria-hidden="true">→</span></Link></div>
        {analytics.isSuccess ? <><FunnelBars rows={[{ label: 'Applied', value: analytics.data.funnel.applied, color: STATUS_COLORS.APPLIED }, { label: 'Screening', value: analytics.data.funnel.screening, color: STATUS_COLORS.SCREENING }, { label: 'Interview', value: analytics.data.funnel.interview, color: STATUS_COLORS.INTERVIEW }, { label: 'Offer', value: analytics.data.funnel.offers, color: STATUS_COLORS.OFFER }]} /><div className="response-rate"><span>Response rate</span><strong>{analytics.data.funnel.responseRatePercent}%</strong></div></> : <div className="chart-placeholder"><span className="chart-placeholder-icon">◎</span><strong>Pipeline insight will appear here</strong><span>Conversion data updates as your applications move forward.</span></div>}
      </article>
    </section>

    <section aria-labelledby="board-heading" className="dashboard-board-section">
      <div className="section-head"><div><span className="card-eyebrow">YOUR SEARCH</span><h2 id="board-heading">Pipeline</h2></div><span className="pipeline-total">{stats.data.total} total</span></div>
      {stats.data.total > BOARD_LIMIT && <p className="muted">Showing your {BOARD_LIMIT} most recently updated applications. Use the Applications page to see all.</p>}
      <div className="board dashboard-board" role="list">
        {STATUSES.map((status) => {
          const items = byStatus(status);
          return <section key={status} className={`board-column board-column-${status.toLowerCase()}${draggedId ? ' board-column-drop-target' : ''}`} role="listitem" aria-label={`${statusLabel(status)} column`} onDragOver={(event) => event.preventDefault()} onDrop={(event) => {
            event.preventDefault(); const id = Number(event.dataTransfer.getData('text/plain')); const app = applications.find((item) => item.id === id);
            if (app && app.status !== status) move.mutate({ id, status, company: app.company }); setDraggedId(null);
          }}>
            <div className="board-column-head"><h3><span className="board-status-dot" style={{ background: STATUS_COLORS[status] }} />{statusLabel(status)}</h3><span className="count">{stats.data.byStatus[status] ?? items.length}</span></div>
            {items.length === 0 ? <div className="board-empty"><EmptyBoardIllustration /><span>Nothing in this stage</span></div> : <ul>{items.map((application) => {
              const followUp = application.nextFollowUpDate ? followUpStatus(application.nextFollowUpDate) : null;
              const hue = companyHue(application.company);
              return <li key={application.id} className="board-card" draggable onDragStart={(event) => { event.dataTransfer.setData('text/plain', String(application.id)); event.dataTransfer.effectAllowed = 'move'; setDraggedId(application.id); }} onDragEnd={() => setDraggedId(null)}>
                <div className="board-card-company"><span className="company-avatar" style={{ '--company-hue': hue % 360 } as CSSProperties} aria-hidden="true">{initials(application.company)}</span><div className="board-card-main"><Link to={`/applications/${application.id}`} className="board-card-title">{application.company}</Link><span className="small board-role">{application.roleTitle}</span></div><details className="board-card-actions"><summary aria-label={`Actions for ${application.company}`} title="More actions">···</summary><div><Link to={`/applications/${application.id}`}>View details</Link><Link to={`/applications/${application.id}/edit`}>Edit application</Link><Link to={`/applications/${application.id}/interview-prep`}>Interview prep</Link></div></details></div>
                {followUp && <span className={`follow-up-badge${followUp.overdue ? ' is-overdue' : ''}`}><span aria-hidden="true">◷</span>{followUp.label}</span>}
                <label className="visually-hidden" htmlFor={`move-${application.id}`}>Change status for {application.company}</label>
                <select id={`move-${application.id}`} className="board-status-select" value={application.status} disabled={move.isPending} onChange={(event) => move.mutate({ id: application.id, status: event.target.value as ApplicationStatus, company: application.company })}>{STATUSES.map((option) => <option key={option} value={option}>{statusLabel(option)}</option>)}</select>
              </li>;
            })}</ul>}
          </section>;
        })}
      </div>
    </section>

    <section className="dashboard-next-grid" aria-label="Upcoming next steps">
      <article className="card next-steps-card"><div className="section-head"><div><span className="card-eyebrow">STAY ON TRACK</span><h2>Upcoming follow-ups</h2></div><Link to="/applications" className="subtle-link">All applications <span aria-hidden="true">→</span></Link></div>
        {followUps.length ? <ul className="upcoming-list">{followUps.map((application) => { const due = followUpStatus(application.nextFollowUpDate!); return <li key={application.id}><Link to={`/applications/${application.id}`} className="upcoming-avatar" style={{ '--company-hue': companyHue(application.company) % 360 } as CSSProperties} aria-hidden="true">{initials(application.company)}</Link><div className="upcoming-copy"><Link to={`/applications/${application.id}`}><strong>{application.company}</strong><span>{application.roleTitle}</span></Link></div><span className={`upcoming-date${due.overdue ? ' is-overdue' : ''}`}>{due.label}</span></li>; })}</ul> : <div className="next-empty"><span className="next-empty-icon">✓</span><div><strong>You’re all caught up</strong><p>Add a follow-up date to keep the next step visible.</p></div></div>}
      </article>
      <article className="card next-steps-card"><div className="section-head"><div><span className="card-eyebrow">ON YOUR CALENDAR</span><h2>Upcoming interviews</h2></div><Link to="/applications" className="subtle-link">View pipeline <span aria-hidden="true">→</span></Link></div>
        {interviews.isSuccess && interviews.data.length ? <ul className="upcoming-list">{interviews.data.map((interview) => <li key={interview.id}><span className="interview-calendar-icon" aria-hidden="true">▣</span><div className="upcoming-copy"><Link to={`/applications/${interview.applicationId}`}><strong>{interview.company}</strong><span>{interview.type.toLowerCase()} · {interview.roleTitle}</span></Link></div><time className="upcoming-date" dateTime={interview.scheduledAt}>{new Date(interview.scheduledAt).toLocaleString(undefined, { month: 'short', day: 'numeric', hour: 'numeric', minute: '2-digit' })}</time></li>)}</ul> : <div className="next-empty"><span className="next-empty-icon calendar">▣</span><div><strong>{interviews.isError ? 'Calendar unavailable' : 'No interviews scheduled'}</strong><p>{interviews.isError ? 'Try again later to load your upcoming interviews.' : 'Add an interview to an application to see it here.'}</p></div></div>}
      </article>
    </section>
  </div>;
}
