import { AxiosError, type AxiosAdapter, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';

/**
 * In-memory stand-in for the JobTrack REST API, plugged in at Axios's adapter level so the real
 * interceptors, services, hooks and components all run. It implements the same contract as the Spring
 * backend (status codes, 404 for foreign ids, 401 for bad/expired tokens) but is NOT the real server.
 */
interface FakeUser { id: number; name: string; email: string; password: string; createdAt: string }
interface Row { id: number; userId: number; [k: string]: unknown }

export function createFakeBackend() {
  const users: FakeUser[] = [];
  const apps: Row[] = [];
  const interviews: Row[] = [];
  const validAccess = new Map<string, number>();
  const validRefresh = new Map<string, { userId: number; familyId: string }>();
  const usedRefresh = new Map<string, { userId: number; familyId: string }>();
  const revokedFamilies = new Set<string>();
  const histories = new Map<number, Row[]>();
  const resumes: Row[] = [];
  const resumeAnalyses: Row[] = [];
  const discoveredJobs: Row[] = [];
  const savedSearches: Row[] = [];
  const dismissedJobs = new Set<string>();
  const trackedJobs = new Set<string>();
  const matchPreferences = new Map<number, { preferredLocation: string | null; remotePreference: 'ANY' | 'REMOTE_ONLY' | 'ONSITE_ONLY'; minSalary: number | null; preferredRoles: string[]; preferredSkills: string[]; experienceLevel: 'ANY' | 'ENTRY_LEVEL' | 'UNDER_3_YEARS' | 'OVER_3_YEARS'; minimumMatchScore: number; recommendationFrequency: 'NEVER' | 'DAILY' | 'WEEKLY'; updatedAt: string | null }>();
  const notificationPreferences = new Map<number, Record<string, unknown>>();
  const emailSuggestions: Row[] = [];
  const interviewPreps: Row[] = [];
  const mockSessions: Row[] = [];
  let seq = 1;
  const stats = { refreshCalls: 0, requests: [] as string[] };

  const publicUser = (u: FakeUser) => ({ id: u.id, name: u.name, email: u.email, createdAt: u.createdAt });
  const strip = ({ userId: _u, ...rest }: Row) => rest;

  function issue(u: FakeUser, familyId = `family-${seq++}`) {
    const accessToken = `access-${u.id}-${seq++}`;
    const refreshToken = `refresh-${u.id}-${seq++}`;
    validAccess.set(accessToken, u.id);
    validRefresh.set(refreshToken, { userId: u.id, familyId });
    return { accessToken, refreshToken, tokenType: 'Bearer', expiresIn: 900, user: publicUser(u) };
  }

  function respond(config: InternalAxiosRequestConfig, status: number, data: unknown): AxiosResponse {
    const response: AxiosResponse = { data, status, statusText: String(status), headers: {}, config, request: {} };
    if (status >= 200 && status < 300) return response;
    throw new AxiosError(`Request failed with status code ${status}`, 'ERR_BAD_REQUEST', config, {}, response);
  }
  const error = (status: number, message: string, fieldErrors: unknown[] = []) =>
    ({ timestamp: new Date().toISOString(), status, message, fieldErrors });

  const adapter: AxiosAdapter = async (config) => {
    const method = (config.method ?? 'get').toLowerCase();
    const url = (config.url ?? '').replace(/\?.*$/, '');
    stats.requests.push(`${method.toUpperCase()} ${url}`);
    const body = typeof config.data === 'string' && config.data ? JSON.parse(config.data) : (config.data ?? {});
    const params = (config.params ?? {}) as Record<string, string | number | undefined>;
    const r = (status: number, data: unknown) => respond(config, status, data);

    // ---- public auth endpoints
    if (method === 'post' && url === '/api/auth/register') {
      if (users.some((u) => u.email === String(body.email).toLowerCase()))
        return r(409, error(409, 'Email is already registered'));
      const u: FakeUser = { id: seq++, name: body.name, email: String(body.email).toLowerCase(), password: body.password, createdAt: new Date().toISOString() };
      users.push(u);
      return r(201, issue(u));
    }
    if (method === 'post' && url === '/api/auth/login') {
      const u = users.find((x) => x.email === String(body.email).toLowerCase() && x.password === body.password);
      return u ? r(200, issue(u)) : r(401, error(401, 'Invalid email or password'));
    }
    if (method === 'post' && url === '/api/auth/password-reset/request') return r(202, undefined);
    if (method === 'post' && url === '/api/auth/password-reset/confirm') {
      const u = users[0];
      if (!u) return r(400, error(400, 'Password reset link is invalid or expired'));
      u.password = String(body.newPassword); return r(200, issue(u));
    }
    if (method === 'post' && url === '/api/auth/password/change') {
      const u = users.find((x) => x.id === userId);
      if (!u || u.password !== body.currentPassword) return r(401, error(401, 'Invalid email or password'));
      u.password = String(body.newPassword); return r(200, issue(u));
    }
    if (method === 'post' && url === '/api/auth/refresh') {
      stats.refreshCalls++;
      const old = validRefresh.get(body.refreshToken);
      if (!old) {
        const replay = usedRefresh.get(body.refreshToken);
        if (replay) revokedFamilies.add(replay.familyId);
        return r(401, error(401, replay ? 'Refresh token reuse detected. Sign in again.' : 'Invalid or expired refresh token'));
      }
      if (revokedFamilies.has(old.familyId)) return r(401, error(401, 'Invalid or expired refresh token'));
      validRefresh.delete(body.refreshToken);
      usedRefresh.set(body.refreshToken, old);
      const u = users.find((x) => x.id === old.userId);
      return u ? r(200, issue(u, old.familyId)) : r(401, error(401, 'Invalid or expired refresh token'));
    }

    // ---- everything else needs a valid access token
    const header = String(config.headers?.get?.('Authorization') ?? '');
    const userId = validAccess.get(header.replace(/^Bearer /, ''));
    if (userId === undefined) return r(401, error(401, 'Authentication required'));

    if (method === 'get' && url === '/api/auth/me') return r(200, publicUser(users.find((u) => u.id === userId)!));
    if (method === 'post' && url === '/api/auth/logout') {
      validRefresh.delete(String(body.refreshToken));
      return r(204, undefined);
    }
    if (method === 'post' && url === '/api/auth/logout-all') {
      for (const [token, session] of validRefresh) if (session.userId === userId) validRefresh.delete(token);
      return r(204, undefined);
    }

    if (url === '/api/matches/preferences' && method === 'get') {
      return r(200, matchPreferences.get(userId) ?? { preferredLocation: null, remotePreference: 'ANY', minSalary: null, preferredRoles: [], preferredSkills: [], experienceLevel: 'ANY', minimumMatchScore: 75, recommendationFrequency: 'NEVER', updatedAt: null });
    }
    if (url === '/api/matches/preferences' && method === 'put') {
      const value = { preferredLocation: body.preferredLocation ?? null,
        remotePreference: body.remotePreference ?? 'ANY', minSalary: body.minSalary ?? null,
        preferredRoles: body.preferredRoles ?? [], preferredSkills: body.preferredSkills ?? [],
        experienceLevel: body.experienceLevel ?? 'ANY', minimumMatchScore: body.minimumMatchScore ?? 75,
        recommendationFrequency: body.recommendationFrequency ?? 'NEVER', updatedAt: new Date().toISOString() };
      matchPreferences.set(userId, value);
      return r(200, value);
    }
    if (url === '/api/matches' && method === 'get') {
      const primaryResume = resumes.find((resume) => resume.userId === userId && resume.primary);
      if (!primaryResume) return r(200, []);
      const skills = ['Java', 'Spring Boot', 'SQL', 'React', 'Docker'];
      return r(200, discoveredJobs.filter((job) => job.active !== false).map((job) => {
        const text = `${job.title} ${job.description}`.toLowerCase();
        const listed = skills.filter((skill) => text.includes(skill.toLowerCase()));
        const matched = listed.filter((skill) => primaryResume.skills instanceof Array
          && (primaryResume.skills as string[]).some((candidate) => candidate.toLowerCase() === skill.toLowerCase()));
        return { id: job.id, jobId: job.id, score: listed.length ? Math.round(60 + 40 * matched.length / listed.length) : 50,
          breakdown: { skills: listed.length ? Math.round(100 * matched.length / listed.length) : 50, seniority: 80, location: 100, salary: 50,
            skillsWeight: 55, seniorityWeight: 20, locationWeight: 15, salaryWeight: 10 },
          matchedSkills: matched, missingSkills: listed.filter((skill) => !matched.includes(skill)),
          explanation: `Matched ${matched.length} of ${listed.length} listed skills.`, job: strip(job), computedAt: new Date().toISOString() };
      }).sort((a, b) => b.score - a.score || a.jobId - b.jobId));
    }
    if (url === '/api/matches/recommendations' && method === 'get') return r(200, []);
    if (url === '/api/ai/career-guidance/history' && method === 'get') return r(200, []);
    if (url === '/api/ai/career-guidance' && method === 'post') return r(200, {
      id: seq++, resumeId: Number(body.resumeId), targetRole: body.targetRole, model: 'jobtrack-fake-v1',
      inputTokens: 0, outputTokens: 0, latencyMs: 0, cached: false, demoMode: true, createdAt: new Date().toISOString(),
      report: { careerSummary: 'DEMO ONLY — no resume-specific advice was generated.', nextActions: [], skillRoadmap: [], applicationStrategy: [], interviewPlan: [], questionsToReflectOn: [] },
    });
    if (url === '/api/notifications/preferences' && method === 'get') {
      return r(200, notificationPreferences.get(userId) ?? { digestEnabled: false, welcomeEmail: true, applicationActivity: false, resumeActivity: false, followUpReminders: true, interviewReminders: true, weeklySummary: false, strongMatches: false, newLoginAlerts: true, passwordChangeAlerts: true, updatedAt: null });
    }
    if (url === '/api/analytics' && method === 'get') {
      const active = apps.filter((item) => item.userId === userId && !item.archivedAt);
      const has = (app: Row, ...statuses: string[]) => (histories.get(app.id) ?? []).some((row) => statuses.includes(String(row.toStatus)));
      const applied = active.filter((app) => has(app, 'APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN')).length;
      const screening = active.filter((app) => has(app, 'SCREENING', 'INTERVIEW', 'OFFER')).length;
      const interviewsCount = active.filter((app) => has(app, 'INTERVIEW', 'OFFER')).length;
      const offers = active.filter((app) => has(app, 'OFFER')).length;
      const responses = active.filter((app) => has(app, 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED')).length;
      const sources = [...new Set(active.map((app) => String(app.source)))].map((source) => {
        const rows = active.filter((app) => app.source === source);
        const replied = rows.filter((app) => has(app, 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED')).length;
        return { source, applications: rows.length, responses: replied, offers: rows.filter((app) => has(app, 'OFFER')).length,
          responseRatePercent: rows.length ? Math.round(100 * replied / rows.length) : 0 };
      });
      const weekStart = new Date(); weekStart.setUTCDate(weekStart.getUTCDate() - ((weekStart.getUTCDay() + 6) % 7));
      const velocity = Array.from({ length: 12 }, (_, index) => { const date = new Date(weekStart); date.setUTCDate(date.getUTCDate() - 7 * (11 - index));
        const key = date.toISOString().slice(0, 10); return { weekStart: key, applications: active.filter((app) => String(app.createdAt).slice(0, 10) >= key && String(app.createdAt).slice(0, 10) < new Date(date.getTime() + 7 * 86400000).toISOString().slice(0, 10)).length }; });
      return r(200, { funnel: { applied, screening, interview: interviewsCount, offers, responseRatePercent: applied ? Math.round(100 * responses / applied) : 0 },
        timeInStage: [], sourceEffectiveness: sources, weeklyVelocity: velocity, skillGaps: [], generatedAt: new Date().toISOString() });
    }
    if (url === '/api/notifications/preferences' && method === 'put') {
      const value = { ...body, updatedAt: new Date().toISOString() }; notificationPreferences.set(userId, value); return r(200, value);
    }
    if (url === '/api/email/gmail' && method === 'get') return r(200, { connected: false, lastSyncAt: null });
    if (url === '/api/email/gmail/connect' && method === 'post') return r(200, { authorizationUrl: 'https://accounts.google.com/test-consent' });
    if (url === '/api/email/gmail' && method === 'delete') return r(204, undefined);
    if (url === '/api/email/suggestions' && method === 'get') return r(200, emailSuggestions.filter((item) => item.userId === userId && !item.resolved).map(strip));
    if (url === '/api/email/suggestions/scan' && method === 'post') {
      const text = `${String(body.subject)} ${String(body.body)}`.toLowerCase();
      const status = text.includes('offer') ? 'OFFER' : text.includes('reject') || text.includes('regret') ? 'REJECTED'
        : text.includes('interview') ? 'INTERVIEW' : text.includes('screening') || text.includes('assessment') ? 'SCREENING' : null;
      const app = apps.find((row) => row.userId === userId && !row.archivedAt && text.includes(String(row.company).toLowerCase()));
      if (!status || !app) return r(400, error(400, 'Could not match this email to a supported status and one active application'));
      const suggestion: Row = { id: seq++, userId, applicationId: app.id, company: app.company, suggestedStatus: status,
        ruleReason: 'Rule matched the email status signal; confirm before updating the application.', createdAt: new Date().toISOString(), resolved: false };
      emailSuggestions.push(suggestion); return r(201, strip(suggestion));
    }
    const suggestionMatch = url.match(/^\/api\/email\/suggestions\/(\d+)\/(accept|dismiss)$/);
    if (suggestionMatch) {
      const suggestion = emailSuggestions.find((item) => item.userId === userId && item.id === Number(suggestionMatch[1]) && !item.resolved);
      if (!suggestion) return r(404, error(404, 'Pending email suggestion not found'));
      suggestion.resolved = true;
      if (suggestionMatch[2] === 'accept') {
        const app = apps.find((item) => item.id === suggestion.applicationId && item.userId === userId);
        if (app) { const previous = app.status; app.status = suggestion.suggestedStatus; app.updatedAt = new Date().toISOString();
          if (previous !== app.status) histories.get(app.id)?.push({ id: seq++, applicationId: app.id, userId, fromStatus: previous, toStatus: app.status, changedAt: new Date().toISOString() }); }
      }
      return r(204, undefined);
    }

    if (url === '/api/jobs/sources' && method === 'get') return r(200, [
      { key: 'ARBEITNOW', name: 'Arbeitnow', enabled: false, credentialsRequired: false, attributionUrl: 'https://www.arbeitnow.com/' },
      { key: 'ADZUNA', name: 'Adzuna', enabled: false, credentialsRequired: true, attributionUrl: 'https://www.adzuna.com/' },
    ]);
    if (url === '/api/jobs' && method === 'get') {
      let rows = discoveredJobs.filter((job) => job.active !== false
        && !dismissedJobs.has(`${userId}:${job.id}`) && !trackedJobs.has(`${userId}:${job.id}`));
      if (params.q) { const q = String(params.q).toLowerCase(); rows = rows.filter((job) => `${job.title} ${job.company} ${job.description}`.toLowerCase().includes(q)); }
      if (params.location) rows = rows.filter((job) => String(job.location ?? '').toLowerCase().includes(String(params.location).toLowerCase()));
      if (params.remote !== undefined) rows = rows.filter((job) => Boolean(job.remote) === (String(params.remote) === 'true'));
      if (params.minSalary !== undefined) rows = rows.filter((job) => Number(job.salaryMax ?? job.salaryMin ?? 0) >= Number(params.minSalary));
      rows.sort((a, b) => String(b.postedAt ?? '').localeCompare(String(a.postedAt ?? '')) || Number(b.id) - Number(a.id));
      const page = Number(params.page ?? 0), size = Number(params.size ?? 20);
      return r(200, { content: rows.slice(page * size, page * size + size).map(strip), page, size, totalElements: rows.length, totalPages: Math.ceil(rows.length / size) });
    }
    const jobAction = url.match(/^\/api\/jobs\/(\d+)\/(track|dismiss)$/);
    if (jobAction) {
      const id = Number(jobAction[1]);
      const job = discoveredJobs.find((item) => item.id === id && item.active !== false);
      if (!job) return r(404, error(404, 'Job not found'));
      const key = `${userId}:${id}`;
      if (jobAction[2] === 'track' && method === 'post') {
        if (trackedJobs.has(key)) return r(409, error(409, 'This job is already in your application tracker'));
        trackedJobs.add(key);
        dismissedJobs.delete(key);
        const now = new Date().toISOString();
        const app: Row = { id: seq++, userId, company: job.company, roleTitle: job.title, status: 'WISHLIST', source: 'DISCOVERED',
          jobUrl: job.url, location: job.location, salaryMin: job.salaryMin, salaryMax: job.salaryMax, appliedDate: null,
          nextFollowUpDate: null, notes: null, tags: ['discovered'], createdAt: now, updatedAt: now, archivedAt: null };
        apps.push(app);
        histories.set(app.id, [{ id: seq++, applicationId: app.id, userId, fromStatus: null, toStatus: 'WISHLIST', changedAt: now }]);
        return r(201, strip(app));
      }
      if (jobAction[2] === 'dismiss' && method === 'post') { dismissedJobs.add(key); return r(204, undefined); }
    }
    if (url === '/api/saved-searches' && method === 'get') return r(200, savedSearches.filter((item) => item.userId === userId).sort((a, b) => String(b.updatedAt).localeCompare(String(a.updatedAt))).map(strip));
    if (url === '/api/saved-searches' && method === 'post') {
      const now = new Date().toISOString();
      const row: Row = { id: seq++, userId, ...body, createdAt: now, updatedAt: now };
      savedSearches.push(row);
      return r(201, strip(row));
    }
    const savedMatch = url.match(/^\/api\/saved-searches\/(\d+)$/);
    if (savedMatch) {
      const row = savedSearches.find((item) => item.userId === userId && item.id === Number(savedMatch[1]));
      if (!row) return r(404, error(404, 'Saved search not found'));
      if (method === 'put') { Object.assign(row, body, { updatedAt: new Date().toISOString() }); return r(200, strip(row)); }
      if (method === 'delete') { savedSearches.splice(savedSearches.indexOf(row), 1); return r(204, undefined); }
    }

    if (url === '/api/resumes' && method === 'get') {
      return r(200, resumes.filter((resume) => resume.userId === userId).map(({ parsed: _parsed, ...resume }) => strip(resume as Row)));
    }
    if (url === '/api/resumes' && method === 'post') {
      const form = body instanceof FormData ? body : undefined;
      const file = form?.get('file');
      const filename = file instanceof File ? file.name : 'resume.pdf';
      const parsed = {
        sections: { Skills: ['Java, Spring Boot, SQL'], Experience: ['Built reliable services with 4 years of experience.'], Education: ['Bachelor of Computer Science'] },
        skills: ['Java', 'Spring Boot', 'SQL'], estimatedYearsExperience: 4,
        education: ['Bachelor of Computer Science'],
        contactStrippedPreview: 'Senior Software Engineer\nSkills\nJava, Spring Boot, SQL\nExperience\nBuilt reliable services with 4 years of experience.\nEducation\nBachelor of Computer Science',
      };
      const row: Row = { id: seq++, userId, originalFilename: filename, sizeBytes: file instanceof File ? file.size : 1200,
        sha256: 'a'.repeat(64), parsedAt: new Date().toISOString(), primary: !resumes.some((resume) => resume.userId === userId && resume.primary),
        createdAt: new Date().toISOString(), skills: parsed.skills, estimatedYearsExperience: 4, education: parsed.education, parsed };
      resumes.push(row);
      return r(201, strip(row));
    }
    const analysisMatch = url.match(/^\/api\/resumes\/(\d+)\/analysis$/);
    if (analysisMatch) {
      const resume = resumes.find((item) => item.userId === userId && item.id === Number(analysisMatch[1]));
      if (!resume) return r(404, error(404, 'Resume not found'));
      if (method === 'get') {
        return r(200, resumeAnalyses.filter((item) => item.userId === userId && item.resumeId === resume.id)
          .sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt))).map(strip));
      }
      if (method === 'post') {
        const previous = resumeAnalyses.some((item) => item.userId === userId && item.resumeId === resume.id
          && item.targetRole === (body.targetRole || null) && item.jobDescription === (body.jobDescription || null));
        const row: Row = {
          id: seq++, userId, resumeId: resume.id, overallScore: 78, atsScore: 80,
          summary: 'A clear technical resume with relevant project work. Verify all claims and add measurable outcomes where supported.',
          skillsDetected: ['Java', 'Spring Boot', 'SQL'], experienceYears: 4,
          sectionFeedback: { summary: 'Add a role-focused summary.', experience: 'Add verified outcomes.', education: 'Keep details easy to scan.', skills: 'Group relevant skills.', projects: 'Explain project impact.' },
          improvementSuggestions: ['Add measurable outcomes only when verifiable.', 'Move the strongest relevant project higher.'], jobMatch: body.jobDescription ? { score: 72, matchedSkills: ['Java'], missingSkills: ['Docker'], verdict: 'Demo score only; verify skills against the job requirements.' } : null,
          subScores: { impact: 76, clarity: 82, keywords: 73, formattingAts: 80, structure: 79 },
          strengths: ['Clear technical focus', 'Relevant project experience'],
          weaknesses: ['Add measurable outcomes to recent work'],
          suggestions: [{ originalBullet: 'Built backend services', rewrittenBullet: 'Built backend services with [verified tools] to deliver [verified outcome]', reason: 'Replace bracketed prompts only with results you can verify.' }],
          missingKeywords: ['Docker', 'CI/CD'], targetRole: body.targetRole || null,
          promptVersion: 'resume-analysis-v2', model: 'jobtrack-fake-v1', inputTokens: 0, outputTokens: 0,
          latencyMs: 0, cached: previous, createdAt: new Date().toISOString(), jobDescription: body.jobDescription || null,
        };
        resumeAnalyses.push(row);
        return r(201, strip(row));
      }
    }
    const resumeMatch = url.match(/^\/api\/resumes\/(\d+)(\/primary)?$/);
    if (resumeMatch) {
      const resume = resumes.find((item) => item.userId === userId && item.id === Number(resumeMatch[1]));
      if (!resume) return r(404, error(404, 'Resume not found'));
      if (resumeMatch[2] && method === 'post') {
        resumes.filter((item) => item.userId === userId).forEach((item) => { item.primary = item.id === resume.id; });
        return r(200, strip(resume));
      }
      if (!resumeMatch[2] && method === 'get') return r(200, strip(resume));
      if (!resumeMatch[2] && method === 'delete') {
        for (let index = resumeAnalyses.length - 1; index >= 0; index--) {
          if (resumeAnalyses[index].resumeId === resume.id) resumeAnalyses.splice(index, 1);
        }
        resumes.splice(resumes.indexOf(resume), 1);
        return r(204, undefined);
      }
    }

    const prepMatch = url.match(/^\/api\/applications\/(\d+)\/interview-prep$/);
    if (prepMatch) {
      const app = apps.find((item) => item.id === Number(prepMatch[1]) && item.userId === userId && !item.archivedAt);
      if (!app) return r(404, error(404, 'Application not found'));
      const resume = resumes.find((item) => item.userId === userId && item.primary);
      if (!resume) return r(400, error(400, 'Upload and select a primary resume before preparing for an interview'));
      if (method === 'get') return r(200, interviewPreps.filter((item) => item.userId === userId && item.applicationId === app.id).sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt))).map(strip));
      if (method === 'post') {
        const previous = interviewPreps.find((item) => item.userId === userId && item.applicationId === app.id && item.resumeId === resume.id);
        if (previous) return r(201, { ...strip(previous), cached: true });
        const now = new Date().toISOString();
        const report = { questions: [
          { category: 'Technical', question: 'How would you design a Spring Boot REST endpoint?', sampleAnswer: 'Use a validated request DTO and enforce ownership in the service.', resumeEvidence: 'Connect your answer to a verified project.', rubric: ['Validation', 'Ownership check'] },
          { category: 'SQL', question: 'How would you improve a slow SQL query?', sampleAnswer: 'Inspect its plan, add a focused index, and compare measured results.', resumeEvidence: 'Use a verified database example.', rubric: ['Query shape', 'EXPLAIN'] },
          { category: 'System design', question: 'How would you design a reliable application tracker?', sampleAnswer: 'Start with user-scoped data, validated APIs, and observable background work.', resumeEvidence: 'Ground this in project work you have done.', rubric: ['Ownership', 'Reliability'] },
          { category: 'Behavioural', question: 'Tell me about a difficult bug you solved.', sampleAnswer: 'Use a real STAR example and a verifiable result.', resumeEvidence: 'Choose a real project from your resume.', rubric: ['Situation', 'Actions'] },
          { category: 'HR', question: 'What would you learn in your first three months?', sampleAnswer: 'Explain practical steps tied to the role.', resumeEvidence: 'Use your own goals.', rubric: ['Specific', 'Practical'] },
        ], companyTalkingPoints: ['Review the role description for team context.'], questionsToAsk: ['What would success look like after 90 days?'] };
        const prep: Row = { id: seq++, userId, applicationId: app.id, resumeId: resume.id, promptVersion: 'interview-preparation-v1', model: 'jobtrack-fake-v1', inputTokens: 0, outputTokens: 0, cached: false, report, createdAt: now };
        interviewPreps.push(prep); return r(201, strip(prep));
      }
    }
    const startMatch = url.match(/^\/api\/interview-prep\/(\d+)\/sessions$/);
    if (startMatch && method === 'post') {
      const prep = interviewPreps.find((item) => item.userId === userId && item.id === Number(startMatch[1]));
      if (!prep) return r(404, error(404, 'Interview preparation not found'));
      const session: Row = { id: seq++, userId, preparationId: prep.id, status: 'OPEN', startedAt: new Date().toISOString(), completedAt: null, totalScore: null, answers: [] };
      mockSessions.push(session); return r(201, strip(session));
    }
    const sessionMatch = url.match(/^\/api\/interview-prep\/sessions\/(\d+)(?:\/answers)?$/);
    if (sessionMatch) {
      const session = mockSessions.find((item) => item.userId === userId && item.id === Number(sessionMatch[1]));
      if (!session) return r(404, error(404, 'Mock interview session not found'));
      if (method === 'get') return r(200, strip(session));
      if (method === 'post' && url.endsWith('/answers')) {
        const prep = interviewPreps.find((item) => item.userId === userId && item.id === session.preparationId)!;
        const index = Number(body.questionIndex);
        if (index < 0 || index >= (prep.report as { questions: unknown[] }).questions.length) return r(400, error(400, 'questionIndex is outside the preparation question list'));
        const answers = session.answers as Row[];
        const value: Row = { id: seq++, userId, questionIndex: index, question: (prep.report as { questions: { question: string }[] }).questions[index].question,
          answer: body.answer, score: 70, feedback: { score: 70, feedback: 'Add a specific example and a result you can verify.', rubricFeedback: ['Addressed the question', 'Add an example'] }, createdAt: new Date().toISOString() };
        const existing = answers.findIndex((item) => item.questionIndex === index);
        if (existing >= 0) answers[existing] = value; else answers.push(value);
        if (answers.length >= (prep.report as { questions: unknown[] }).questions.length) {
          session.status = 'COMPLETED'; session.totalScore = Math.round(answers.reduce((sum, item) => sum + Number(item.score), 0) / answers.length); session.completedAt = new Date().toISOString();
        }
        return r(200, strip(session));
      }
    }

    const owned = () => apps.filter((a) => a.userId === userId);
    const active = () => owned().filter((a) => !a.archivedAt);
    const notFound = () => r(404, error(404, 'Application not found'));

    if (url === '/api/applications/stats' && method === 'get') {
      const byStatus: Record<string, number> = { WISHLIST: 0, APPLIED: 0, SCREENING: 0, INTERVIEW: 0, OFFER: 0, REJECTED: 0, WITHDRAWN: 0 };
      active().forEach((a) => byStatus[a.status as string]++);
      return r(200, { total: active().length, byStatus });
    }
    if ((url === '/api/applications' || url === '/api/applications/archived') && method === 'get') {
      let rows = url.endsWith('/archived') ? owned().filter((a) => Boolean(a.archivedAt)) : active();
      if (params.status) rows = rows.filter((a) => a.status === params.status);
      if (params.q) {
        const q = String(params.q).toLowerCase();
        rows = rows.filter((a) => String(a.company).toLowerCase().includes(q) || String(a.roleTitle).toLowerCase().includes(q));
      }
      const [field, dir] = String(params.sort ?? 'createdAt,desc').split(',');
      rows = [...rows].sort((a, b) => {
        const av = String(a[field] ?? ''), bv = String(b[field] ?? '');
        return (av < bv ? -1 : av > bv ? 1 : a.id - b.id) * (dir === 'desc' ? -1 : 1);
      });
      const size = Number(params.size ?? 20), page = Number(params.page ?? 0);
      return r(200, { content: rows.slice(page * size, page * size + size).map(strip), page, size, totalElements: rows.length, totalPages: Math.ceil(rows.length / size) });
    }
    if (url === '/api/applications' && method === 'post') {
      const now = new Date().toISOString();
      const row: Row = { id: seq++, userId, ...body, tags: body.tags ?? [], source: body.source ?? 'MANUAL', archivedAt: null, createdAt: now, updatedAt: now };
      apps.push(row);
      histories.set(row.id, [{ id: seq++, applicationId: row.id, userId, fromStatus: null, toStatus: row.status, changedAt: now }]);
      return r(201, strip(row));
    }

    if (url === '/api/applications/export.csv' && method === 'get') {
      return r(200, new Blob(['company,roleTitle,status\r\n'], { type: 'text/csv' }));
    }

    const m = url.match(/^\/api\/applications\/(\d+)(\/(?:status|history|restore|interviews(?:\/(\d+))?))?$/);
    if (!m) return r(404, error(404, 'Resource not found'));
    const app = owned().find((a) => a.id === Number(m[1]));
    if (!app) return notFound(); // foreign and missing ids look identical
    const sub = m[2];

    if (sub === '/history' && method === 'get') return r(200, histories.get(app.id) ?? []);
    if (sub === '/restore' && method === 'post') {
      if (!app.archivedAt) return notFound();
      app.archivedAt = null;
      return r(200, strip(app));
    }

    if (!sub) {
      if (app.archivedAt) return notFound();
      if (method === 'get') return r(200, strip(app));
      if (method === 'put') {
        const previous = app.status;
        Object.assign(app, body, { updatedAt: new Date().toISOString() });
        if (previous !== app.status) histories.get(app.id)?.push({ id: seq++, applicationId: app.id, userId, fromStatus: previous, toStatus: app.status, changedAt: new Date().toISOString() });
        return r(200, strip(app));
      }
      if (method === 'delete') {
        app.archivedAt = new Date().toISOString();
        return r(204, undefined);
      }
    }
    if (sub === '/status' && method === 'patch') {
      const previous = app.status;
      app.status = body.status;
      app.updatedAt = new Date().toISOString();
      if (previous !== app.status) histories.get(app.id)?.push({ id: seq++, applicationId: app.id, userId, fromStatus: previous, toStatus: app.status, changedAt: new Date().toISOString() });
      return r(200, strip(app));
    }
    if (sub?.startsWith('/interviews')) {
      const list = () => interviews.filter((i) => i.applicationId === app.id);
      if (!m[3]) {
        if (method === 'get') return r(200, list().sort((a, b) => String(a.scheduledAt).localeCompare(String(b.scheduledAt))).map(strip));
        if (method === 'post') { const row: Row = { id: seq++, userId, applicationId: app.id, ...body }; interviews.push(row); return r(201, strip(row)); }
      } else {
        const iv = list().find((i) => i.id === Number(m[3]));
        if (!iv) return r(404, error(404, 'Interview not found'));
        if (method === 'put') { Object.assign(iv, body); return r(200, strip(iv)); }
        if (method === 'delete') { interviews.splice(interviews.indexOf(iv), 1); return r(204, undefined); }
      }
    }
    return r(405, error(405, 'Method not allowed'));
  };

  return {
    adapter,
    stats,
    /** Simulates the 15-minute access token timing out. */
    expireAccessTokens: () => validAccess.clear(),
    /** Simulates the 7-day refresh token timing out / being revoked. */
    expireRefreshTokens: () => validRefresh.clear(),
    seedApplication: (userEmail: string, data: Record<string, unknown>) => {
      const u = users.find((x) => x.email === userEmail)!;
      const now = new Date().toISOString();
      const row: Row = { id: seq++, userId: u.id, tags: [], source: 'MANUAL', archivedAt: null, ...data, createdAt: now, updatedAt: now };
      apps.push(row);
      histories.set(row.id, [{ id: seq++, applicationId: row.id, userId: u.id, fromStatus: null, toStatus: row.status, changedAt: now }]);
      return row.id;
    },
    seedDiscoveredJob: (data: Record<string, unknown>) => {
      const now = new Date().toISOString();
      const row: Row = { id: seq++, userId: 0, source: 'ARBEITNOW', sourceName: 'Arbeitnow', title: 'Java Engineer', company: 'Acme',
        location: 'Remote', remote: true, salaryMin: null, salaryMax: null, description: 'Build reliable Java services.',
        url: 'https://jobs.example.test/java-engineer', postedAt: now, active: true, ...data };
      discoveredJobs.push(row);
      return Number(row.id);
    },
  };
}
