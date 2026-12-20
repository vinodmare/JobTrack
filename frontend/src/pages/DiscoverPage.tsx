import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useCallback, useEffect, useMemo, useState, type FormEvent } from 'react';
import { useSearchParams } from 'react-router-dom';
import { jobService } from '../api/jobs';
import { getErrorMessage } from '../api/client';
import type { JSearchParams, JSearchJob, JobSearchParams, SavedSearch, SavedSearchFrequency } from '../api/types';
import { Drawer } from '../components/ui';
import { EmptyState, ErrorState, Loading } from '../components/StateViews';
import { Pagination } from '../components/Pagination';
import { useToast } from '../components/Toast';
import { formatDate, useDocumentTitle } from '../lib';

const PAGE_SIZE = 10;
type Filters = { q: string; location: string; remote: '' | 'true' | 'false'; minSalary: string };
const emptyFilters: Filters = { q: '', location: '', remote: '', minSalary: '' };
type Arrangement = '' | 'REMOTE' | 'ONSITE' | 'HYBRID';
type LiveFilters = { q: string; location: string; workArrangement: Arrangement; employmentType: string; datePosted: string; minSalary: string; maxSalary: string; company: string; experienceLevel: string; country: string };

function arrangementFromParams(params: URLSearchParams): Arrangement {
  const value = params.get('workArrangement');
  if (value === 'REMOTE' || value === 'ONSITE' || value === 'HYBRID') return value;
  const legacyRemote = params.get('remote');
  return legacyRemote === 'true' ? 'REMOTE' : legacyRemote === 'false' ? 'ONSITE' : '';
}

function toParams(filters: Filters, page: number): JobSearchParams {
  return { q: filters.q || undefined, location: filters.location || undefined,
    remote: filters.remote === '' ? undefined : filters.remote === 'true',
    minSalary: filters.minSalary ? Number(filters.minSalary) : undefined, page, size: PAGE_SIZE };
}

export function DiscoverPage() {
  useDocumentTitle('Discover jobs');
  const queryClient = useQueryClient();
  const toast = useToast();
  const [searchParams, setSearchParams] = useSearchParams();
  const readLiveFilters = useCallback((params: URLSearchParams): LiveFilters => ({
    q: params.get('q') ?? '', location: params.get('location') ?? '', workArrangement: arrangementFromParams(params),
    employmentType: params.get('employmentType') ?? '', datePosted: params.get('datePosted') ?? '',
    minSalary: params.get('minSalary') ?? '', maxSalary: params.get('maxSalary') ?? '',
    company: params.get('company') ?? '', experienceLevel: params.get('experienceLevel') ?? '', country: params.get('country') ?? 'in',
  }), []);
  const [liveFilters, setLiveFilters] = useState<LiveFilters>(() => readLiveFilters(new URLSearchParams(searchParams)));
  useEffect(() => setLiveFilters(readLiveFilters(new URLSearchParams(searchParams))), [searchParams, readLiveFilters]);
  const livePage = Math.max(1, Number(searchParams.get('page') || 1));
  const liveParams: JSearchParams = useMemo(() => ({
    q: searchParams.get('q') ?? '', location: searchParams.get('location') || undefined,
    workArrangement: arrangementFromParams(searchParams) || undefined,
    employmentType: searchParams.get('employmentType') || undefined, datePosted: searchParams.get('datePosted') || undefined,
    minSalary: searchParams.has('minSalary') ? Number(searchParams.get('minSalary')) : undefined,
    maxSalary: searchParams.has('maxSalary') ? Number(searchParams.get('maxSalary')) : undefined,
    company: searchParams.get('company') || undefined, experienceLevel: searchParams.get('experienceLevel') || undefined,
    country: searchParams.get('country') || 'in', cursor: searchParams.get('cursor') || undefined, page: livePage,
  }), [searchParams, livePage]);
  const liveJobs = useQuery({ queryKey: ['jsearch', liveParams], queryFn: () => jobService.liveSearch(liveParams), enabled: liveParams.q.trim().length >= 2, placeholderData: keepPreviousData });
  const [liveCursors, setLiveCursors] = useState<Record<number, string>>({ 1: '' });
  useEffect(() => {
    const cursor = liveJobs.data?.nextCursor;
    if (cursor) setLiveCursors((current) => ({ ...current, [liveJobs.data!.page + 1]: cursor }));
  }, [liveJobs.data]);
  const [selectedJob, setSelectedJob] = useState<JSearchJob | null>(null);
  const closeDetails = useCallback(() => setSelectedJob(null), []);
  const liveDetails = useQuery({ queryKey: ['jsearch-details', selectedJob?.externalId, liveParams.country], queryFn: () => jobService.liveJobDetails(selectedJob!.externalId, liveParams.country), enabled: Boolean(selectedJob), staleTime: 15 * 60_000 });
  const [filters, setFilters] = useState<Filters>(emptyFilters);
  const [page, setPage] = useState(0);
  const [savedName, setSavedName] = useState('');
  const [editingSearchId, setEditingSearchId] = useState<number | null>(null);
  const params = useMemo(() => toParams(filters, page), [filters, page]);
  const jobs = useQuery({ queryKey: ['jobs', 'search', params], queryFn: () => jobService.search(params), placeholderData: keepPreviousData });
  const sources = useQuery({ queryKey: ['jobs', 'sources'], queryFn: jobService.sources });
  const saved = useQuery({ queryKey: ['saved-searches'], queryFn: jobService.savedSearches });

  const refreshJobs = () => queryClient.invalidateQueries({ queryKey: ['jobs'] });
  const track = useMutation({ mutationFn: jobService.track, onSuccess: (app) => {
    void refreshJobs(); void queryClient.invalidateQueries({ queryKey: ['applications'] }); void queryClient.invalidateQueries({ queryKey: ['stats'] });
    toast.success(`${app.company} added to your wishlist`);
  }, onError: (e) => toast.error(getErrorMessage(e, 'Could not track this job')) });
  const dismiss = useMutation({ mutationFn: jobService.dismiss, onSuccess: () => { void refreshJobs(); toast.success('Job hidden from your results'); }, onError: (e) => toast.error(getErrorMessage(e, 'Could not dismiss this job')) });
  const save = useMutation({ mutationFn: ({ id, input }: { id: number | null; input: Parameters<typeof jobService.createSavedSearch>[0] }) =>
    id === null ? jobService.createSavedSearch(input) : jobService.updateSavedSearch(id, input), onSuccess: () => {
    void queryClient.invalidateQueries({ queryKey: ['saved-searches'] }); setSavedName(''); setEditingSearchId(null); toast.success('Saved search updated');
  }, onError: (e) => toast.error(getErrorMessage(e, 'Could not save this search')) });
  const removeSaved = useMutation({ mutationFn: jobService.deleteSavedSearch, onSuccess: () => {
    void queryClient.invalidateQueries({ queryKey: ['saved-searches'] }); toast.success('Saved search deleted');
  }, onError: (e) => toast.error(getErrorMessage(e, 'Could not delete saved search')) });
  const trackLive = useMutation({ mutationFn: (job: JSearchJob) => jobService.trackLive(job.externalId, liveParams.country), onSuccess: (application) => {
    void queryClient.invalidateQueries({ queryKey: ['jsearch'] }); void queryClient.invalidateQueries({ queryKey: ['jobs'] });
    void queryClient.invalidateQueries({ queryKey: ['applications'] }); void queryClient.invalidateQueries({ queryKey: ['stats'] });
    closeDetails(); toast.success(`${application.company} added to your wishlist`);
  }, onError: (error) => toast.error(getErrorMessage(error, 'Could not save this job to your wishlist')) });

  function applySaved(search: SavedSearch) {
    setFilters({ q: search.keywords ?? '', location: search.location ?? '',
      remote: search.remote === null ? '' : search.remote ? 'true' : 'false', minSalary: search.minSalary?.toString() ?? '' });
    setPage(0);
  }

  function saveCurrent() {
    if (!savedName.trim()) { toast.error('Enter a name for this search'); return; }
    save.mutate({ id: editingSearchId, input: { name: savedName.trim(), keywords: filters.q || undefined, location: filters.location || undefined,
      remote: filters.remote === '' ? null : filters.remote === 'true', minSalary: filters.minSalary ? Number(filters.minSalary) : null,
      frequency: 'NEVER' as SavedSearchFrequency } });
  }

  function submitLiveSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (liveFilters.q.trim().length < 2) { toast.error('Enter at least two characters to search live jobs'); return; }
    const next = new URLSearchParams();
    next.set('q', liveFilters.q.trim());
    if (liveFilters.location.trim()) next.set('location', liveFilters.location.trim());
    if (liveFilters.workArrangement) next.set('workArrangement', liveFilters.workArrangement);
    if (liveFilters.employmentType) next.set('employmentType', liveFilters.employmentType);
    if (liveFilters.datePosted) next.set('datePosted', liveFilters.datePosted);
    if (liveFilters.minSalary) next.set('minSalary', liveFilters.minSalary);
    if (liveFilters.maxSalary) next.set('maxSalary', liveFilters.maxSalary);
    if (liveFilters.company.trim()) next.set('company', liveFilters.company.trim());
    if (liveFilters.experienceLevel) next.set('experienceLevel', liveFilters.experienceLevel);
    next.set('country', liveFilters.country); next.set('page', '1');
    setLiveCursors({ 1: '' });
    setSearchParams(next);
  }

  function goLivePage(page: number) {
    const next = new URLSearchParams(searchParams);
    next.set('page', String(page));
    const cursor = liveCursors[page];
    if (page > 1 && !cursor) return;
    if (cursor) next.set('cursor', cursor); else next.delete('cursor');
    setSearchParams(next);
  }

  return <>
    <div className="page-head"><div><h1>Discover jobs</h1><p className="subtitle">Find a role and add it to your application wishlist.</p></div></div>
    <section className="live-search-section" aria-labelledby="live-search-title">
      <div className="live-search-heading"><div><span className="card-eyebrow">LIVE JOB MARKET</span><h2 id="live-search-title">Search opportunities from across the web</h2><p>Search with JSearch. Your RapidAPI key stays on the backend.</p></div><span className="live-search-mark" aria-hidden="true">↗</span></div>
      <form className="live-search-form card" role="search" aria-label="Search live job listings" onSubmit={submitLiveSearch}>
        <div className="field live-query"><label htmlFor="live-job-query">Job title or keywords</label><input id="live-job-query" type="search" value={liveFilters.q} onChange={(e) => setLiveFilters({ ...liveFilters, q: e.target.value })} placeholder="e.g. Java developer, product designer" /></div>
        <div className="field"><label htmlFor="live-job-location">Location</label><input id="live-job-location" value={liveFilters.location} onChange={(e) => setLiveFilters({ ...liveFilters, location: e.target.value })} placeholder="City or region" /></div>
        <div className="field"><label htmlFor="live-job-country">Country</label><select id="live-job-country" value={liveFilters.country} onChange={(e) => setLiveFilters({ ...liveFilters, country: e.target.value })}><option value="in">India</option><option value="us">United States</option><option value="gb">United Kingdom</option><option value="ca">Canada</option><option value="au">Australia</option></select></div>
        <div className="field"><label htmlFor="live-job-type">Employment type</label><select id="live-job-type" value={liveFilters.employmentType} onChange={(e) => setLiveFilters({ ...liveFilters, employmentType: e.target.value })}><option value="">Any type</option><option value="FULLTIME">Full-time</option><option value="PARTTIME">Part-time</option><option value="CONTRACTOR">Contract</option><option value="INTERN">Internship</option></select></div>
        <div className="field"><label htmlFor="live-job-posted">Posted</label><select id="live-job-posted" value={liveFilters.datePosted} onChange={(e) => setLiveFilters({ ...liveFilters, datePosted: e.target.value })}><option value="">Any time</option><option value="today">Today</option><option value="3days">Last 3 days</option><option value="week">Last week</option><option value="month">Last month</option></select></div>
        <div className="field"><label htmlFor="live-job-work">Work arrangement</label><select id="live-job-work" value={liveFilters.workArrangement} onChange={(e) => setLiveFilters({ ...liveFilters, workArrangement: e.target.value as Arrangement })}><option value="">Any arrangement</option><option value="REMOTE">Remote</option><option value="ONSITE">On-site</option><option value="HYBRID">Hybrid</option></select></div>
        <div className="field"><label htmlFor="live-job-exp">Experience</label><select id="live-job-exp" value={liveFilters.experienceLevel} onChange={(e) => setLiveFilters({ ...liveFilters, experienceLevel: e.target.value })}><option value="">Any experience</option><option value="NO_EXPERIENCE">Entry level</option><option value="UNDER_3_YEARS">Under 3 years</option><option value="OVER_3_YEARS">3+ years</option></select></div>
        <div className="field"><label htmlFor="live-job-company">Company</label><input id="live-job-company" value={liveFilters.company} onChange={(e) => setLiveFilters({ ...liveFilters, company: e.target.value })} placeholder="Any employer" /></div>
        <div className="field"><label htmlFor="live-job-salary">Salary range · min</label><input id="live-job-salary" type="number" min="0" value={liveFilters.minSalary} onChange={(e) => setLiveFilters({ ...liveFilters, minSalary: e.target.value })} placeholder="No minimum" /></div>
        <div className="field"><label htmlFor="live-job-salary-max">Salary max</label><input id="live-job-salary-max" type="number" min="0" value={liveFilters.maxSalary} onChange={(e) => setLiveFilters({ ...liveFilters, maxSalary: e.target.value })} placeholder="No maximum" /></div>
        <div className="live-search-actions"><button className="btn btn-primary" type="submit">Search jobs <span aria-hidden="true">→</span></button></div>
      </form>
      <div className="live-results-section">
        {liveParams.q.trim().length < 2 ? <div className="live-search-hint"><span className="hint-search-icon" aria-hidden="true">⌕</span><div><strong>Start with a title, company, or skill</strong><span>Results update from live public job listings.</span></div></div> : <>
          <div className="section-head"><div><h3>Live results for “{liveParams.q}”</h3>{liveJobs.data && <span className="muted small">Page {liveJobs.data.page}{liveJobs.data.hasMore ? ' · More results available' : ''} · Results fetched {formatDate(liveJobs.data.fetchedAt)}</span>}</div>{liveJobs.isFetching && <span className="live-loading"><i />Searching</span>}</div>
          {liveJobs.isPending && !liveJobs.data && <div className="live-job-grid" aria-label="Loading live job listings" aria-busy="true">{Array.from({ length: 4 }, (_, index) => <article className="live-job-card live-job-skeleton" key={index}><span className="skeleton" /><span className="skeleton" /><span className="skeleton" /><span className="skeleton" /></article>)}</div>}
          {liveJobs.isError && <ErrorState message={getErrorMessage(liveJobs.error, 'Could not search live jobs')} onRetry={() => void liveJobs.refetch()} />}
          {liveJobs.isSuccess && liveJobs.data.jobs.length === 0 && <EmptyState title="No live jobs match these filters"><p>Try a broader title, another location, or a different date range.</p></EmptyState>}
          {liveJobs.isSuccess && liveJobs.data.jobs.length > 0 && <div className="live-job-grid">{liveJobs.data.jobs.map((job) => <article className="live-job-card" key={job.externalId}>
            <div className="live-job-top"><span className="live-company-logo">{job.logoUrl ? <img src={job.logoUrl} alt="" loading="lazy" referrerPolicy="no-referrer" /> : job.company.split(/\s+/).filter(Boolean).slice(0, 2).map((part) => part[0]).join('').toUpperCase()}</span><div className="live-job-badges">{job.matchPercent != null && <span className="match-pill">{job.matchPercent}% match</span>}<span className="source-pill">JSearch</span><span className="remote-pill">{job.workArrangement === 'ONSITE' ? 'On-site' : job.workArrangement === 'HYBRID' ? 'Hybrid' : 'Remote'}</span></div></div>
            <h4><a href={job.applyUrl ?? undefined} target="_blank" rel="noreferrer">{job.title}</a></h4><p className="live-company-name">{job.company}</p>
            <div className="live-job-meta"><span>{job.location || 'Location not listed'}</span>{job.employmentType && <span>{job.employmentType.toLowerCase().replaceAll('_', ' ')}</span>}</div>
            {(job.salaryMin !== null || job.salaryMax !== null) && <p className="live-salary">{job.salaryCurrency ? `${job.salaryCurrency} ` : ''}{job.salaryMin?.toLocaleString() ?? '—'}{job.salaryMax !== null ? ` – ${job.salaryMax.toLocaleString()}` : '+'}</p>}
            <p className="live-job-description">{job.description || 'Open the details to view the full job description.'}</p>
            <div className="live-job-foot"><span>{job.postedAt ? `Posted ${formatDate(job.postedAt)}` : job.publisher || 'External listing'}</span><div className="row-actions"><button className="btn" type="button" onClick={() => setSelectedJob(job)}>View details</button>{job.applyUrl && <a className="btn" href={job.applyUrl} target="_blank" rel="noopener noreferrer">Apply ↗</a>}<button className="btn btn-primary" type="button" disabled={trackLive.isPending} onClick={() => trackLive.mutate(job)}>Save to Wishlist</button></div></div>
          </article>)}</div>}
          {liveJobs.data?.jobs.length ? <div className="live-pagination"><button className="btn" type="button" disabled={livePage <= 1 || liveJobs.isFetching} onClick={() => goLivePage(livePage - 1)}>Previous</button><span>Page {livePage}</span><button className="btn" type="button" disabled={!liveJobs.data.hasMore || liveJobs.isFetching} onClick={() => goLivePage(livePage + 1)}>Next</button></div> : null}
        </>}
      </div>
    </section>

    <Drawer open={Boolean(selectedJob)} title={liveDetails.data?.title ?? selectedJob?.title ?? 'Job details'} onClose={closeDetails} className="job-details-drawer">
      {selectedJob && <div className="job-details-content">
        <div className="job-details-company"><span className="live-company-logo">{selectedJob.logoUrl ? <img src={selectedJob.logoUrl} alt="" referrerPolicy="no-referrer" /> : selectedJob.company.slice(0, 1).toUpperCase()}</span><div><strong>{liveDetails.data?.company ?? selectedJob.company}</strong><span>{liveDetails.data?.location ?? selectedJob.location ?? 'Location not listed'}</span></div></div>
        {liveDetails.isPending && <Loading label="Loading full job details…" />}{liveDetails.isError && <ErrorState message={getErrorMessage(liveDetails.error, 'Could not load full job details')} onRetry={() => void liveDetails.refetch()} />}
        {liveDetails.data && <><div className="job-details-pills">{liveDetails.data.employmentType && <span>{liveDetails.data.employmentType.toLowerCase().replaceAll('_', ' ')}</span>}<span>{liveDetails.data.workArrangement === 'ONSITE' ? 'On-site' : liveDetails.data.workArrangement === 'HYBRID' ? 'Hybrid' : 'Remote'}</span>{liveDetails.data.postedAt && <span>Posted {formatDate(liveDetails.data.postedAt)}</span>}</div>
          {(liveDetails.data.salaryMin !== null || liveDetails.data.salaryMax !== null) && <p className="live-salary">{liveDetails.data.salaryCurrency ? `${liveDetails.data.salaryCurrency} ` : ''}{liveDetails.data.salaryMin?.toLocaleString() ?? '—'}{liveDetails.data.salaryMax !== null ? ` – ${liveDetails.data.salaryMax.toLocaleString()}` : '+'}</p>}
          <h3>About the role</h3><div className="job-details-description">{liveDetails.data.description || 'The source did not provide a full description.'}</div>
          {liveDetails.data.highlights.length > 0 && <><h3>Key details</h3><ul className="job-highlight-list">{liveDetails.data.highlights.map((highlight, index) => <li key={`${index}-${highlight}`}>{highlight}</li>)}</ul></>}
          <div className="job-details-actions"><button className="btn btn-primary" type="button" disabled={trackLive.isPending} onClick={() => trackLive.mutate(liveDetails.data!)}>{trackLive.isPending ? 'Saving…' : 'Save to Wishlist'}</button>{liveDetails.data.applyUrl && <a className="btn" href={liveDetails.data.applyUrl} target="_blank" rel="noreferrer">Apply on company site ↗</a>}</div>
        </>}
      </div>}
    </Drawer>
    <form className="filters card" role="search" aria-label="Filter discovered jobs" onSubmit={(e) => { e.preventDefault(); setPage(0); }}>
      <div className="field"><label htmlFor="job-query">Keywords</label><input id="job-query" type="search" value={filters.q} onChange={(e) => { setFilters({ ...filters, q: e.target.value }); setPage(0); }} placeholder="Role, skill, or company" /></div>
      <div className="field"><label htmlFor="job-location">Location</label><input id="job-location" value={filters.location} onChange={(e) => { setFilters({ ...filters, location: e.target.value }); setPage(0); }} placeholder="City or country" /></div>
      <div className="field"><label htmlFor="job-remote">Work type</label><select id="job-remote" value={filters.remote} onChange={(e) => { setFilters({ ...filters, remote: e.target.value as Filters['remote'] }); setPage(0); }}><option value="">Any</option><option value="true">Remote</option><option value="false">On-site or hybrid</option></select></div>
      <div className="field"><label htmlFor="job-min-salary">Minimum salary</label><input id="job-min-salary" type="number" min="0" value={filters.minSalary} onChange={(e) => { setFilters({ ...filters, minSalary: e.target.value }); setPage(0); }} placeholder="Any" /></div>
      <div className="job-save-row"><label className="visually-hidden" htmlFor="saved-search-name">Saved search name</label><input id="saved-search-name" value={savedName} onChange={(e) => setSavedName(e.target.value)} placeholder="Name this search" /><button className="btn" type="button" disabled={save.isPending} onClick={saveCurrent}>{save.isPending ? 'Saving…' : editingSearchId === null ? 'Save search' : 'Update search'}</button>{editingSearchId !== null && <button className="btn" type="button" onClick={() => { setEditingSearchId(null); setSavedName(''); }}>Cancel edit</button>}</div>
    </form>

    <section aria-labelledby="saved-searches-heading">
      <div className="section-head"><h2 id="saved-searches-heading">Saved searches</h2></div>
      {saved.isError && <ErrorState message={getErrorMessage(saved.error, 'Could not load saved searches')} onRetry={() => saved.refetch()} />}
      {saved.data && saved.data.length > 0 && <ul className="saved-search-list">{saved.data.map((item) => <li key={item.id} className="saved-search-item"><button className="btn" type="button" onClick={() => applySaved(item)}>{item.name}</button><span className="muted small">{[item.keywords, item.location, item.remote === null ? null : item.remote ? 'Remote' : 'On-site/hybrid'].filter(Boolean).join(' · ') || 'No filters'}</span><button className="btn" type="button" onClick={() => { applySaved(item); setSavedName(item.name); setEditingSearchId(item.id); }}>Edit</button><button className="btn btn-danger-outline" type="button" disabled={removeSaved.isPending} onClick={() => removeSaved.mutate(item.id)} aria-label={`Delete ${item.name}`}>Delete</button></li>)}</ul>}
      {saved.data?.length === 0 && <p className="muted small">Saved searches are private to your account.</p>}
    </section>

    <section aria-labelledby="job-results-heading">
      <div className="section-head"><h2 id="job-results-heading">Matching jobs</h2>{jobs.data && <span className="muted" aria-live="polite">{jobs.data.totalElements} found</span>}</div>
      {jobs.isPending && <Loading label="Loading job listings…" />}
      {jobs.isError && <ErrorState message={getErrorMessage(jobs.error, 'Could not load job listings')} onRetry={() => jobs.refetch()} />}
      {jobs.isSuccess && jobs.data.content.length === 0 && <EmptyState title="No jobs match this search">
        <p>Job feeds are optional. Enable the free Arbeitnow feed with <code>JOB_DISCOVERY_ENABLED=true</code> and <code>ARBEITNOW_ENABLED=true</code>. Adzuna requires personal API credentials.</p>
        {sources.data?.map((source) => <p key={source.key} className="small">{source.name}: {source.enabled ? 'enabled' : source.credentialsRequired ? 'disabled or credentials missing' : 'disabled'} · <a href={source.attributionUrl} target="_blank" rel="noreferrer">source information</a></p>)}
        <p className="small muted">Listings link back to their source. Arbeitnow is intended here for personal/demo use; review its terms before other use.</p>
      </EmptyState>}
      {jobs.isSuccess && jobs.data.content.length > 0 && <div className="job-list">
        {jobs.data.content.map((job) => {
          const source = sources.data?.find((s) => s.key === job.source);
          return <article className="card job-card" key={job.id}>
            <div className="job-card-head"><div><h3><a href={job.url} target="_blank" rel="noreferrer">{job.title}</a></h3><p className="job-company">{job.company}</p></div><span className="badge">{job.workArrangement === 'REMOTE' ? 'Remote' : job.workArrangement === 'HYBRID' ? 'Hybrid' : 'On-site'}</span></div>
            <p className="muted">{job.location || 'Location not provided'}{job.salaryMin !== null || job.salaryMax !== null ? ` · ${job.salaryMin?.toLocaleString() ?? '—'}–${job.salaryMax?.toLocaleString() ?? '—'}` : ''}{job.postedAt ? ` · Posted ${formatDate(job.postedAt)}` : ''}</p>
            <p className="job-description">{job.description}</p>
            <div className="job-card-foot"><a href={source?.attributionUrl ?? job.url} target="_blank" rel="noreferrer">Source: {job.sourceName}</a><span className="muted small">Updated {formatDate(job.fetchedAt)}</span><div className="row-actions"><button type="button" className="btn btn-primary" onClick={() => track.mutate(job.id)} disabled={track.isPending}>Track this</button><button type="button" className="btn" onClick={() => dismiss.mutate(job.id)} disabled={dismiss.isPending}>Dismiss</button></div></div>
          </article>;
        })}
      </div>}
      {jobs.data && <Pagination page={jobs.data.page} totalPages={jobs.data.totalPages} onChange={setPage} />}
    </section>
  </>;
}
