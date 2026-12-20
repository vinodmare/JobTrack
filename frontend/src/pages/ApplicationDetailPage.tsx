import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import axios from 'axios';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { applicationService } from '../api/applications';
import { getErrorMessage } from '../api/client';
import { STATUSES, type ApplicationStatus } from '../api/types';
import { ConfirmButton } from '../components/ConfirmButton';
import { InterviewSection } from '../components/InterviewSection';
import { ErrorState, Loading } from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { useToast } from '../components/Toast';
import { formatDate, formatSalary, statusLabel, useDocumentTitle } from '../lib';

export function ApplicationDetailPage() {
  const id = Number(useParams().id);
  const navigate = useNavigate();
  const toast = useToast();
  const queryClient = useQueryClient();

  const query = useQuery({
    queryKey: ['applications', 'detail', id],
    queryFn: () => applicationService.get(id),
    enabled: Number.isInteger(id) && id > 0,
  });
  const history = useQuery({ queryKey: ['applications', 'history', id], queryFn: () => applicationService.history(id), enabled: Number.isInteger(id) && id > 0 });
  useDocumentTitle(query.data ? `${query.data.company} – ${query.data.roleTitle}` : 'Application');

  const invalidate = () => {
    queryClient.invalidateQueries({ queryKey: ['applications'] });
    queryClient.invalidateQueries({ queryKey: ['stats'] });
  };

  const changeStatus = useMutation({
    mutationFn: (status: ApplicationStatus) => applicationService.changeStatus(id, status),
    onSuccess: (a) => {
      toast.success(`Status changed to ${statusLabel(a.status)}`);
      invalidate();
    },
    onError: (e) => toast.error(getErrorMessage(e, 'Could not change the status')),
  });

  const archive = useMutation({
    mutationFn: () => applicationService.archive(id),
    onSuccess: () => {
      toast.success('Application archived');
      queryClient.removeQueries({ queryKey: ['applications', 'detail', id] });
      invalidate();
      navigate('/applications', { replace: true });
    },
    onError: (e) => toast.error(getErrorMessage(e, 'Could not archive the application')),
  });

  if (!Number.isInteger(id) || id <= 0) return <ErrorState message="Application not found" />;
  if (query.isPending) return <Loading label="Loading application…" />;
  if (query.isError) {
    const notFound = axios.isAxiosError(query.error) && query.error.response?.status === 404;
    return (
      <>
        <ErrorState message={notFound ? 'Application not found' : getErrorMessage(query.error, 'Could not load the application')} onRetry={notFound ? undefined : () => query.refetch()} />
        <p>
          <Link to="/applications">Back to applications</Link>
        </p>
      </>
    );
  }

  const a = query.data;
  return (
    <>
      <p>
        <Link to="/applications">← All applications</Link>
      </p>
      <div className="page-head">
        <div>
          <h1>{a.company}</h1>
          <p className="subtitle">{a.roleTitle}</p>
        </div>
        <div className="row-actions">
          <Link to={`/applications/${a.id}/edit`} className="btn">
            Edit
          </Link>
          <ConfirmButton label="Archive application" confirmLabel="Yes, archive application" onConfirm={() => archive.mutate()} disabled={archive.isPending} />
        </div>
      </div>

      <section className="card" aria-label="Application details">
        <div className="status-row">
          <StatusBadge status={a.status} />
          <label htmlFor="detail-status">Change status</label>
          <select id="detail-status" value={a.status} disabled={changeStatus.isPending} onChange={(e) => changeStatus.mutate(e.target.value as ApplicationStatus)}>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {statusLabel(s)}
              </option>
            ))}
          </select>
        </div>
        <dl className="details">
          <dt>Location</dt>
          <dd>{a.location ?? '—'}</dd>
          <dt>Salary range</dt>
          <dd>{formatSalary(a.salaryMin, a.salaryMax)}</dd>
          <dt>Applied</dt>
          <dd>{formatDate(a.appliedDate)}</dd>
          <dt>Next follow-up</dt>
          <dd>{formatDate(a.nextFollowUpDate)}</dd>
          <dt>Source</dt>
          <dd>{a.source[0] + a.source.slice(1).toLowerCase()}</dd>
          <dt>Tags</dt>
          <dd>{a.tags.length ? a.tags.join(', ') : '—'}</dd>
          <dt>Job posting</dt>
          <dd>
            {a.jobUrl ? (
              <a href={a.jobUrl} target="_blank" rel="noopener noreferrer">
                {a.jobUrl}
              </a>
            ) : (
              '—'
            )}
          </dd>
          <dt>Notes</dt>
          <dd className="notes">{a.notes ?? '—'}</dd>
        </dl>
      </section>

      <section className="card" aria-labelledby="history-heading">
        <h2 id="history-heading">Status history</h2>
        {history.isPending && <p role="status">Loading status history…</p>}
        {history.isError && <ErrorState message={getErrorMessage(history.error, 'Could not load status history')} onRetry={() => history.refetch()} />}
        {history.isSuccess && history.data.length === 0 && <p className="muted">No status changes recorded.</p>}
        {history.isSuccess && history.data.length > 0 && (
          <ol className="status-timeline" aria-label="Status history timeline">
            {history.data.map((entry) => (
              <li key={entry.id}>
                {entry.fromStatus ? `${statusLabel(entry.fromStatus)} → ` : 'Created as '}{statusLabel(entry.toStatus)}
                <time dateTime={entry.changedAt}>{new Date(entry.changedAt).toLocaleString()}</time>
              </li>
            ))}
          </ol>
        )}
      </section>

      <InterviewSection applicationId={a.id} />
    </>
  );
}
