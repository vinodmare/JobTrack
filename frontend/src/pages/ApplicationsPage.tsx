import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useEffect, useRef, useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { applicationService } from '../api/applications';
import { getErrorMessage } from '../api/client';
import { STATUSES, type ApplicationStatus } from '../api/types';
import { Pagination } from '../components/Pagination';
import { EmptyState, ErrorState, Loading } from '../components/StateViews';
import { StatusBadge } from '../components/StatusBadge';
import { formatDate, statusLabel, useDocumentTitle } from '../lib';
import { useToast } from '../components/Toast';

const PAGE_SIZE = 10;
const DEFAULT_SORT = 'createdAt,desc';
const SORT_OPTIONS: { value: string; label: string }[] = [
  { value: 'createdAt,desc', label: 'Newest added' },
  { value: 'createdAt,asc', label: 'Oldest added' },
  { value: 'updatedAt,desc', label: 'Recently updated' },
  { value: 'company,asc', label: 'Company A–Z' },
  { value: 'company,desc', label: 'Company Z–A' },
  { value: 'appliedDate,desc', label: 'Applied date, newest' },
  { value: 'appliedDate,asc', label: 'Applied date, oldest' },
  { value: 'nextFollowUpDate,asc', label: 'Follow-up, soonest' },
];

export function ApplicationsPage() {
  useDocumentTitle('Applications');
  const [params, setParams] = useSearchParams();
  const queryClient = useQueryClient();
  const toast = useToast();
  const archived = params.get('archived') === 'true';

  const q = params.get('q') ?? '';
  const status = (STATUSES as readonly string[]).includes(params.get('status') ?? '') ? (params.get('status') as ApplicationStatus) : '';
  const sort = SORT_OPTIONS.some((o) => o.value === params.get('sort')) ? (params.get('sort') as string) : DEFAULT_SORT;
  const page = Math.max(0, (Number(params.get('page')) || 1) - 1); // URL is 1-based, API is 0-based

  // The search box is local state, debounced into the URL so each keystroke is not a request.
  const [search, setSearch] = useState(q);
  useEffect(() => setSearch(q), [q]);
  useEffect(() => {
    if (search === q) return;
    const t = window.setTimeout(() => update({ q: search, page: null }), 300);
    return () => window.clearTimeout(t);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [search]);

  // The debounce timer below outlives the render that created it, so `update` must read the LATEST params,
  // not the ones from its own render (react-router's functional setSearchParams is also render-scoped).
  // Without this, a pending search update would overwrite a filter the user changed in the meantime.
  const latestParams = useRef(params);
  latestParams.current = params;

  function update(changes: Record<string, string | null>) {
    const next = new URLSearchParams(latestParams.current);
    for (const [k, v] of Object.entries(changes)) {
      if (v === null || v === '') next.delete(k);
      else next.set(k, v);
    }
    latestParams.current = next; // two updates in the same tick must also compose
    setParams(next, { replace: true });
  }

  const query = useQuery({
    queryKey: ['applications', 'list', { q, status, sort, page, archived }],
    queryFn: () => archived ? applicationService.archived(page, PAGE_SIZE) : applicationService.list({ q, status, sort, page, size: PAGE_SIZE }),
    placeholderData: keepPreviousData,
  });
  const exportCsv = useMutation({
    mutationFn: applicationService.exportCsv,
    onSuccess: (blob) => {
      const href = URL.createObjectURL(blob);
      const link = document.createElement('a');
      link.href = href;
      link.download = 'jobtrack-applications.csv';
      link.click();
      URL.revokeObjectURL(href);
      toast.success('CSV export downloaded');
    },
    onError: (e) => toast.error(getErrorMessage(e, 'Could not export applications')),
  });
  const restore = useMutation({
    mutationFn: applicationService.restore,
    onSuccess: () => { queryClient.invalidateQueries({ queryKey: ['applications'] }); queryClient.invalidateQueries({ queryKey: ['stats'] }); toast.success('Application restored'); },
    onError: (e) => toast.error(getErrorMessage(e, 'Could not restore application')),
  });

  const filtersActive = q !== '' || status !== '';

  return (
    <>
      <div className="page-head">
        <h1>{archived ? 'Archived applications' : 'Applications'}</h1>
        <div className="row-actions">
          <button type="button" className="btn" onClick={() => update({ archived: archived ? null : 'true', page: null, status: null, q: null })}>
            {archived ? 'View active applications' : 'View archived'}
          </button>
          {!archived && <button type="button" className="btn" onClick={() => exportCsv.mutate()} disabled={exportCsv.isPending}>{exportCsv.isPending ? 'Exporting…' : 'Export CSV'}</button>}
          {!archived && <Link to="/applications/new" className="btn btn-primary">Add application</Link>}
        </div>
      </div>

      {!archived && <form className="filters card" role="search" aria-label="Filter applications" onSubmit={(e) => e.preventDefault()}>
        <div className="field">
          <label htmlFor="search">Search company or role</label>
          <input id="search" type="search" value={search} onChange={(e) => setSearch(e.target.value)} placeholder="e.g. Acme or Engineer" />
        </div>
        <div className="field">
          <label htmlFor="status-filter">Status</label>
          <select id="status-filter" value={status} onChange={(e) => update({ status: e.target.value, page: null })}>
            <option value="">All statuses</option>
            {STATUSES.map((s) => (
              <option key={s} value={s}>
                {statusLabel(s)}
              </option>
            ))}
          </select>
        </div>
        <div className="field">
          <label htmlFor="sort">Sort by</label>
          <select id="sort" value={sort} onChange={(e) => update({ sort: e.target.value === DEFAULT_SORT ? null : e.target.value, page: null })}>
            {SORT_OPTIONS.map((o) => (
              <option key={o.value} value={o.value}>
                {o.label}
              </option>
            ))}
          </select>
        </div>
      </form>}

      {query.isPending && <Loading label="Loading applications…" />}
      {query.isError && <ErrorState message={getErrorMessage(query.error, 'Could not load applications')} onRetry={() => query.refetch()} />}

      {query.isSuccess && query.data.content.length === 0 && (
        archived ? (
          <EmptyState title="No archived applications" />
        ) : filtersActive ? (
          <EmptyState title="No applications match your filters">
            <button type="button" className="btn" onClick={() => setParams({}, { replace: true })}>
              Clear filters
            </button>
          </EmptyState>
        ) : (
          <EmptyState title="No applications yet">
            <p>Add your first application to start tracking.</p>
            <Link to="/applications/new" className="btn btn-primary">
              Add application
            </Link>
          </EmptyState>
        )
      )}

      {query.isSuccess && query.data.content.length > 0 && (
        <>
          <p className="muted" aria-live="polite">
            {query.data.totalElements} {query.data.totalElements === 1 ? 'application' : 'applications'}
            {query.isPlaceholderData && ' · updating…'}
          </p>
          <div className="table-wrap">
            <table>
              <caption className="visually-hidden">Job applications</caption>
              <thead>
                <tr>
                  <th scope="col">Company</th>
                  <th scope="col">Role</th>
                  <th scope="col">Status</th>
                  <th scope="col">Applied</th>
                  <th scope="col">Follow-up</th>
                  <th scope="col">Location</th>
                  {archived && <th scope="col">Action</th>}
                </tr>
              </thead>
              <tbody>
                {query.data.content.map((a) => (
                  <tr key={a.id}>
                    <th scope="row">
                      <Link to={`/applications/${a.id}`}>{a.company}</Link>
                    </th>
                    <td>{a.roleTitle}</td>
                    <td>
                      <StatusBadge status={a.status} />
                    </td>
                    <td>{formatDate(a.appliedDate)}</td>
                    <td>{formatDate(a.nextFollowUpDate)}</td>
                    <td>{a.location ?? '—'}</td>
                    {archived && <td><button type="button" className="btn" disabled={restore.isPending} onClick={() => restore.mutate(a.id)}>Restore</button></td>}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          <Pagination page={query.data.page} totalPages={query.data.totalPages} onChange={(p) => update({ page: p === 0 ? null : String(p + 1) })} />
        </>
      )}
    </>
  );
}
