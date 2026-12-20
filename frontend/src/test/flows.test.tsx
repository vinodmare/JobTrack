import { QueryClient } from '@tanstack/react-query';
import { fireEvent, render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { afterEach, beforeEach, describe, expect, it } from 'vitest';
import { setAdapterForTests } from '../api/client';
import App from '../App';
import { tokenStore } from '../auth/tokenStore';
import { createFakeBackend } from './fakeBackend';

let backend: ReturnType<typeof createFakeBackend>;

function renderApp(initialPath = '/') {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  return render(
    <MemoryRouter initialEntries={[initialPath]}>
      <App queryClient={queryClient} />
    </MemoryRouter>,
  );
}

async function register(user: ReturnType<typeof userEvent.setup>, name = 'Ada Lovelace', email = 'ada@example.com') {
  await user.click(await screen.findByRole('link', { name: 'Create one' }));
  await user.type(await screen.findByLabelText(/^Name/), name);
  await user.type(screen.getByLabelText(/^Email/), email);
  await user.type(screen.getByLabelText(/^Password/), 'Password123!');
  await user.click(screen.getByRole('button', { name: 'Create account' }));
  await screen.findByRole('heading', { name: 'Dashboard' });
}

async function addApplication(user: ReturnType<typeof userEvent.setup>, company: string, role: string, status: string) {
  await user.type(screen.getByLabelText(/^Company/), company);
  await user.type(screen.getByLabelText(/^Role title/), role);
  await user.selectOptions(screen.getByLabelText(/^Status/), status);
  await user.click(screen.getByRole('button', { name: 'Add application' }));
  await screen.findByRole('heading', { name: company });
}

beforeEach(() => {
  backend = createFakeBackend();
  setAdapterForTests(backend.adapter);
});
afterEach(() => setAdapterForTests(undefined));

describe('route protection', () => {
  it('redirects an unauthenticated visitor from a protected page to the login page', async () => {
    renderApp('/applications');
    expect(await screen.findByRole('heading', { name: 'Sign in to JobTrack' })).toBeInTheDocument();
  });

  it('shows login validation errors and a server error for wrong credentials', async () => {
    const user = userEvent.setup();
    renderApp('/login');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByText('Email is required')).toBeInTheDocument();
    expect(screen.getByText('Password is required')).toBeInTheDocument();

    await user.type(screen.getByLabelText(/^Email/), 'nobody@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'wrong-password');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password');
  });

  it('reports an already-registered email on the email field', async () => {
    const user = userEvent.setup();
    renderApp('/register');
    await user.type(screen.getByLabelText(/^Name/), 'Ada');
    await user.type(screen.getByLabelText(/^Email/), 'ada@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'Password123!');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    await screen.findByRole('heading', { name: 'Dashboard' });
    await user.click(screen.getByRole('button', { name: 'Log out' }));

    await user.click(await screen.findByRole('link', { name: 'Create one' }));
    await user.type(screen.getByLabelText(/^Name/), 'Ada again');
    await user.type(screen.getByLabelText(/^Email/), 'ADA@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'Password123!');
    await user.click(screen.getByRole('button', { name: 'Create account' }));
    expect(await screen.findByText('Email is already registered')).toBeInTheDocument();
  });
});

describe('full user journey', () => {
  it('shows a user-scoped analytics funnel and source effectiveness table', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Analytics Co', 'Engineer', 'APPLIED');
    await user.click(screen.getByRole('link', { name: 'Analytics' }));
    await screen.findByRole('heading', { name: 'Analytics' });
    expect(screen.getByText('1', { selector: '.analytics-stat' })).toBeInTheDocument();
    expect(screen.getByRole('row', { name: /MANUAL 1 0 0 0%/ })).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Application conversion funnel' })).toBeInTheDocument();
  });

  it('creates and confirms an email status suggestion instead of changing status silently', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Acme', 'Backend Engineer', 'APPLIED');
    await user.click(screen.getByRole('link', { name: 'Notifications' }));
    await screen.findByRole('heading', { name: 'Notifications and email tracking' });
    await user.type(screen.getByLabelText('Subject'), 'Interview invitation from Acme');
    await user.type(screen.getByLabelText('Email body'), 'Acme would like to schedule an interview next week.');
    await user.click(screen.getByRole('button', { name: 'Create suggestion' }));
    expect(await screen.findByText('Status suggestion created for your review')).toBeInTheDocument();
    const card = screen.getByRole('heading', { name: 'Acme: suggest interview' }).closest('article')!;
    await user.click(within(card).getByRole('button', { name: 'Confirm status' }));
    expect(await screen.findByText('Suggestion updated')).toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: 'Applications' }));
    expect(await screen.findByText('Interview', { selector: '.badge-interview' })).toBeInTheDocument();
  });

  it('prepares for an application interview and scores a complete mock session', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Resumes' }));
    await user.upload(screen.getByLabelText('Choose a PDF or DOCX resume'), new File(['%PDF prep'], 'prep.pdf', { type: 'application/pdf' }));
    await screen.findByRole('heading', { name: 'prep.pdf' });
    await user.click(screen.getByRole('link', { name: 'Dashboard' }));
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Interview Co', 'Java Engineer', 'APPLIED');
    await user.click(screen.getByRole('button', { name: 'Add interview' }));
    fireEvent.change(screen.getByLabelText(/^Date and time/), { target: { value: '2030-01-15T10:00' } });
    await user.click(screen.getByRole('button', { name: 'Add interview' }));
    await screen.findByText('Interview added');
    await user.click(screen.getByRole('link', { name: 'Prepare' }));
    await screen.findByRole('heading', { name: 'Interview preparation' });
    await user.click(screen.getByRole('button', { name: 'Prepare for this interview' }));
    expect(await screen.findByRole('heading', { name: /Technical: How would you design a Spring Boot REST endpoint/ })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Start mock interview' }));
    await screen.findByText('Mock interview started');
    const questionNames = [/Technical:/, /SQL:/, /System design:/, /Behavioural:/, /HR:/];
    for (const title of questionNames) {
      const item = screen.getByRole('heading', { name: title }).closest('li')!;
      await user.type(within(item).getByLabelText('Your answer'), 'I would start from a real example, explain the actions, and give a result I can verify.');
      await user.click(within(item).getByRole('button', { name: 'Submit answer' }));
      await within(item).findByText('Score: 70/100');
    }
    expect(await screen.findByText('Session complete: 70/100')).toBeInTheDocument();
  });

  it('shows explainable job matches, saves preferences, and pre-fills resume tailoring', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    backend.seedDiscoveredJob({ title: 'Java Backend Engineer', description: 'Java and Spring Boot services', company: 'Acme' });
    await user.click(screen.getByRole('link', { name: 'Resumes' }));
    await user.upload(screen.getByLabelText('Choose a PDF or DOCX resume'), new File(['%PDF match'], 'match.pdf', { type: 'application/pdf' }));
    await screen.findByRole('heading', { name: 'match.pdf' });
    await user.click(screen.getByRole('link', { name: 'Job matches' }));
    await screen.findByRole('heading', { name: 'Job matches' });
    expect(await screen.findByRole('heading', { name: 'Java Backend Engineer' })).toBeInTheDocument();
    expect(screen.getByText('Spring Boot')).toBeInTheDocument();
    await user.type(screen.getByLabelText('Preferred location'), 'Bengaluru');
    await user.selectOptions(screen.getByLabelText('Work type'), 'REMOTE_ONLY');
    await user.type(screen.getByLabelText('Preferred job roles'), 'Java Developer, Spring Boot Developer');
    await user.type(screen.getByLabelText('Preferred skills'), 'Java, SQL, Spring Boot');
    await user.selectOptions(screen.getByLabelText('Experience level'), 'ENTRY_LEVEL');
    await user.clear(screen.getByLabelText('Minimum recommendation match (%)'));
    await user.type(screen.getByLabelText('Minimum recommendation match (%)'), '82');
    await user.selectOptions(screen.getByLabelText('Recommendation email frequency'), 'WEEKLY');
    await user.click(screen.getByRole('button', { name: 'Save preferences' }));
    expect(await screen.findByText('Matching preferences saved')).toBeInTheDocument();
    expect(screen.getByLabelText('Preferred job roles')).toHaveValue('Java Developer, Spring Boot Developer');
    expect(screen.getByLabelText('Recommendation email frequency')).toHaveValue('WEEKLY');
    await user.click(screen.getByRole('link', { name: 'Tailor my resume' }));
    expect(await screen.findByRole('heading', { name: 'Resume analysis' })).toBeInTheDocument();
    expect(screen.getByLabelText('Target role (optional)')).toHaveValue('Java Backend Engineer');
    expect(screen.getByLabelText('Job description (optional)')).toHaveValue('Java and Spring Boot services');
  });

  it('searches discovered jobs, saves a private search, tracks one, and dismisses another', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    backend.seedDiscoveredJob({ title: 'Java Engineer', company: 'Acme Labs', remote: true, salaryMin: 100000, salaryMax: 140000 });
    backend.seedDiscoveredJob({ title: 'Java Platform Developer', company: 'Globex', remote: true, salaryMin: 90000, salaryMax: 120000 });

    await user.click(screen.getByRole('link', { name: 'Discover jobs' }));
    await screen.findByRole('heading', { name: 'Discover jobs' });
    await user.type(screen.getByLabelText('Keywords'), 'Java');
    expect(await screen.findByRole('heading', { name: 'Java Engineer' })).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Java Platform Developer' })).toBeInTheDocument();
    await user.type(screen.getByLabelText('Saved search name'), 'Remote Java');
    await user.click(screen.getByRole('button', { name: 'Save search' }));
    expect(await screen.findByRole('button', { name: 'Remote Java' })).toBeInTheDocument();

    const acmeCard = screen.getByRole('heading', { name: 'Java Engineer' }).closest('article')!;
    await user.click(within(acmeCard).getByRole('button', { name: 'Track this' }));
    expect(await screen.findByText('Acme Labs added to your wishlist')).toBeInTheDocument();
    expect(screen.queryByRole('heading', { name: 'Java Engineer' })).not.toBeInTheDocument();

    const globexCard = screen.getByRole('heading', { name: 'Java Platform Developer' }).closest('article')!;
    await user.click(within(globexCard).getByRole('button', { name: 'Dismiss' }));
    expect(await screen.findByRole('heading', { name: 'No jobs match this search' })).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Delete Remote Java' }));
    expect(await screen.findByText('Saved searches are private to your account.')).toBeInTheDocument();
    await user.click(screen.getByRole('link', { name: 'Applications' }));
    expect(await screen.findByRole('link', { name: 'Acme Labs' })).toBeInTheDocument();
  });

  it('register → create → edit → change status → add interview → search/filter → expired token → logout → login', async () => {
    const user = userEvent.setup();
    renderApp('/');

    // register lands on an empty dashboard
    await register(user);
    expect(screen.getByText('No applications yet')).toBeInTheDocument();
    expect(tokenStore.getRefresh()).not.toBeNull();

    // create
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Acme', 'Backend Engineer', 'APPLIED');
    expect(await screen.findByText('Added Acme')).toBeInTheDocument();

    // edit
    await user.click(screen.getByRole('link', { name: 'Edit' }));
    const company = await screen.findByLabelText(/^Company/);
    await user.clear(company);
    await user.type(company, 'Acme Inc');
    await user.click(screen.getByRole('button', { name: 'Save changes' }));
    await screen.findByRole('heading', { name: 'Acme Inc' });

    // change status from the detail page
    await user.selectOptions(screen.getByLabelText('Change status'), 'INTERVIEW');
    expect(await screen.findByText('Status changed to Interview')).toBeInTheDocument();

    // add an interview
    await user.click(screen.getByRole('button', { name: 'Add interview' }));
    await user.click(screen.getByRole('button', { name: 'Add interview' })); // submit with empty date -> validation
    expect(await screen.findByText('Date and time are required')).toBeInTheDocument();
    await user.selectOptions(screen.getByLabelText(/^Type/), 'TECHNICAL');
    fireEvent.change(screen.getByLabelText(/^Date and time/), { target: { value: '2030-01-15T10:00' } });
    await user.type(screen.getByLabelText(/^Notes/), 'System design');
    await user.click(screen.getByRole('button', { name: 'Add interview' }));
    expect(await screen.findByText('Interview added')).toBeInTheDocument();
    const interviews = await screen.findByRole('list', { name: 'Scheduled interviews' });
    expect(within(interviews).getByText('Technical')).toBeInTheDocument();
    expect(within(interviews).getByText('System design')).toBeInTheDocument();

    // a second application, then search + filter on the list page
    await user.click(screen.getByRole('link', { name: 'Add application' }));
    await addApplication(user, 'Globex', 'Platform Engineer', 'WISHLIST');
    await user.click(screen.getByRole('link', { name: 'Applications' }));
    await screen.findByRole('heading', { name: 'Applications' });
    expect(await screen.findByRole('link', { name: 'Acme Inc' })).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Globex' })).toBeInTheDocument();

    await user.type(screen.getByLabelText('Search company or role'), 'glob');
    await vi_waitForGone(() => screen.queryByRole('link', { name: 'Acme Inc' }));
    expect(screen.getByRole('link', { name: 'Globex' })).toBeInTheDocument();

    await user.clear(screen.getByLabelText('Search company or role'));
    await user.selectOptions(screen.getByLabelText('Status'), 'INTERVIEW');
    // the cleared search is debounced into the URL, so wait for Acme (Interview) to appear
    expect(await screen.findByRole('link', { name: 'Acme Inc' }, { timeout: 3000 })).toBeInTheDocument();
    expect(screen.queryByRole('link', { name: 'Globex' })).not.toBeInTheDocument();

    await user.selectOptions(screen.getByLabelText('Status'), 'REJECTED');
    expect(await screen.findByText('No applications match your filters')).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Clear filters' }));
    expect(await screen.findByRole('link', { name: 'Globex' })).toBeInTheDocument();

    // expired ACCESS token: the next call must transparently refresh and still succeed
    expect(backend.stats.refreshCalls).toBe(0);
    backend.expireAccessTokens();
    await user.click(screen.getByRole('link', { name: 'Dashboard' }));
    expect(await screen.findByRole('heading', { name: 'Pipeline' })).toBeInTheDocument();
    expect(backend.stats.refreshCalls).toBe(1);
    expect(screen.queryByText(/session has expired/i)).not.toBeInTheDocument();

    // move a card on the board
    await user.selectOptions(screen.getByLabelText('Change status for Globex'), 'APPLIED');
    expect(await screen.findByText('Moved Globex to Applied')).toBeInTheDocument();

    // logout
    await user.click(screen.getByRole('button', { name: 'Log out' }));
    expect(await screen.findByRole('heading', { name: 'Sign in to JobTrack' })).toBeInTheDocument();
    expect(tokenStore.getRefresh()).toBeNull();
    expect(tokenStore.getAccess()).toBeNull();

    // login again: data is still there
    await user.type(screen.getByLabelText(/^Email/), 'ada@example.com');
    await user.type(screen.getByLabelText(/^Password/), 'Password123!');
    await user.click(screen.getByRole('button', { name: 'Sign in' }));
    expect(await screen.findByRole('heading', { name: 'Pipeline' })).toBeInTheDocument();
    expect(screen.getByText('Total applications')).toBeInTheDocument();
  }, 10_000);

  it('sends the user back to the login page when BOTH tokens have expired', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Acme', 'Dev', 'APPLIED');

    backend.expireAccessTokens();
    backend.expireRefreshTokens();
    await user.click(screen.getByRole('link', { name: 'Applications' }));

    expect(await screen.findByRole('heading', { name: 'Sign in to JobTrack' })).toBeInTheDocument();
    expect(await screen.findByText('Your session has expired. Please sign in again.')).toBeInTheDocument();
    expect(tokenStore.getRefresh()).toBeNull();
  });

  it('restores the session after a page reload using the stored refresh token', async () => {
    const user = userEvent.setup();
    const first = renderApp('/');
    await register(user);
    first.unmount();

    // "reload": fresh app instance, access token gone from memory, refresh token still in localStorage
    const refresh = tokenStore.getRefresh();
    tokenStore.clear();
    window.localStorage.setItem('jobtrack.refreshToken', refresh!);
    renderApp('/');
    expect(await screen.findByRole('heading', { name: 'Dashboard' })).toBeInTheDocument();
    expect(backend.stats.refreshCalls).toBe(1);
  });

  it('shows a 404 state for an application that does not exist (or belongs to someone else)', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    const foreign = backend.seedApplication('ada@example.com', { company: 'X', roleTitle: 'Y', status: 'APPLIED' });
    renderApp(`/applications/${foreign + 1000}`);
    expect(await screen.findByText('Application not found')).toBeInTheDocument();
  });

  it('shows an error state with a working retry when the API fails', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    let fail = true;
    const original = backend.adapter;
    setAdapterForTests(async (config) => {
      if (fail && config.url === '/api/applications/stats') {
        fail = false;
        const { AxiosError } = await import('axios');
        throw new AxiosError('boom', 'ERR_NETWORK', config);
      }
      return original(config);
    });
    await user.click(screen.getByRole('link', { name: 'Applications' }));
    await user.click(screen.getByRole('link', { name: 'Dashboard' }));
    expect(await screen.findByRole('alert')).toHaveTextContent(/cannot reach the server/i);
    await user.click(screen.getByRole('button', { name: 'Try again' }));
    expect(await screen.findByText('No applications yet')).toBeInTheDocument();
  });

  it('shows the status timeline, archives/restores an application, and supports manual drag and drop', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Acme', 'Engineer', 'APPLIED');
    await user.selectOptions(screen.getByLabelText('Change status'), 'INTERVIEW');
    const timeline = await screen.findByRole('list', { name: 'Status history timeline' });
    expect(within(timeline).getByText(/Applied → Interview/)).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Archive application' }));
    await user.click(screen.getByRole('button', { name: 'Yes, archive application' }));
    expect(await screen.findByRole('heading', { name: 'Applications' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'View archived' }));
    expect(await screen.findByRole('heading', { name: 'Archived applications' })).toBeInTheDocument();
    expect(await screen.findByRole('link', { name: 'Acme' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Restore' }));
    expect(await screen.findByText('Application restored')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Use dark theme' }));
    expect(document.documentElement.dataset.theme).toBe('dark');
  });

  it('uses the native board drop target to update an application status', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Add your first application' }));
    await addApplication(user, 'Globex', 'Engineer', 'WISHLIST');
    await user.click(screen.getByRole('link', { name: 'Dashboard' }));
    const card = screen.getByRole('link', { name: 'Globex' }).closest('li');
    let draggedId = '';
    const dataTransfer = { setData: (_type: string, value: string) => { draggedId = value; }, getData: () => draggedId, effectAllowed: 'move' };
    fireEvent.dragStart(card!, { dataTransfer });
    fireEvent.drop(screen.getByRole('listitem', { name: 'Applied column' }), { dataTransfer });
    expect(await screen.findByText('Moved Globex to Applied')).toBeInTheDocument();
  });

  it('uploads a resume, shows the contact-stripped parsed preview, and selects the primary resume', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Resumes' }));
    await screen.findByRole('heading', { name: 'Resume library' });

    const file = new File(['%PDF test bytes'], 'backend-resume.pdf', { type: 'application/pdf' });
    await user.upload(screen.getByLabelText('Choose a PDF or DOCX resume'), file);
    expect(await screen.findByText('Resume uploaded and parsed')).toBeInTheDocument();
    expect(await screen.findByRole('heading', { name: 'backend-resume.pdf' })).toBeInTheDocument();
    expect(screen.getByText('Java, Spring Boot, SQL')).toBeInTheDocument();
    expect(screen.getByRole('region', { name: 'Education' })).toHaveTextContent('Bachelor of Computer Science');
    expect(screen.getByText('Primary resume')).toBeInTheDocument();

    await user.upload(screen.getByLabelText('Choose a PDF or DOCX resume'), new File(['%PDF another'], 'candidate-two.pdf', { type: 'application/pdf' }));
    expect(await screen.findByRole('heading', { name: 'candidate-two.pdf' })).toBeInTheDocument();
    await user.click(screen.getByRole('button', { name: 'Make primary' }));
    expect(await screen.findByText('Primary resume updated')).toBeInTheDocument();
    expect(screen.getByText('Primary resume')).toBeInTheDocument();
  });

  it('runs resume analysis, shows report sections, and keeps an analysis history', async () => {
    const user = userEvent.setup();
    renderApp('/');
    await register(user);
    await user.click(screen.getByRole('link', { name: 'Resumes' }));
    await user.upload(screen.getByLabelText('Choose a PDF or DOCX resume'), new File(['%PDF analysis'], 'analysis-resume.pdf', { type: 'application/pdf' }));
    await screen.findByRole('heading', { name: 'analysis-resume.pdf' });
    await user.click(screen.getByRole('link', { name: 'Analyze with AI' }));
    await screen.findByRole('heading', { name: 'Resume analysis' });
    await user.type(screen.getByLabelText('Target role (optional)'), 'Backend Engineer');
    await user.type(screen.getByLabelText('Job description (optional)'), 'Build reliable Java services with Docker.');
    await user.click(screen.getByRole('button', { name: 'Analyze resume' }));
    expect(await screen.findByText('Resume analysis complete')).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'Overall resume score 78 out of 100' })).toBeInTheDocument();
    expect(screen.getByText('Backend Engineer')).toBeInTheDocument();
    await user.click(screen.getByText('Rewrite suggestion 1'));
    expect(screen.getByText('Built backend services with [verified tools] to deliver [verified outcome]')).toBeInTheDocument();

    await user.click(screen.getByRole('button', { name: 'Analyze resume' }));
    expect(await screen.findByText('Analysis loaded from cache')).toBeInTheDocument();
    expect(screen.getByRole('heading', { name: 'Analysis history' })).toBeInTheDocument();
    expect(screen.getByLabelText('Analysis score history')).toHaveTextContent('/100');
  });
});

import { waitFor } from '@testing-library/react';
async function vi_waitForGone(probe: () => unknown) {
  await waitFor(() => expect(probe()).toBeNull(), { timeout: 3000 });
}
