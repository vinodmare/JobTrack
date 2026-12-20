export const STATUSES = ['WISHLIST', 'APPLIED', 'SCREENING', 'INTERVIEW', 'OFFER', 'REJECTED', 'WITHDRAWN'] as const;
export type ApplicationStatus = (typeof STATUSES)[number];
export const APPLICATION_SOURCES = ['MANUAL', 'DISCOVERED', 'EMAIL'] as const;
export type ApplicationSource = (typeof APPLICATION_SOURCES)[number];

export const INTERVIEW_TYPES = ['PHONE', 'TECHNICAL', 'ONSITE', 'HR'] as const;
export type InterviewType = (typeof INTERVIEW_TYPES)[number];

export interface User {
  id: number;
  name: string;
  email: string;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  refreshToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export interface Application {
  id: number;
  company: string;
  roleTitle: string;
  status: ApplicationStatus;
  jobUrl: string | null;
  location: string | null;
  salaryMin: number | null;
  salaryMax: number | null;
  appliedDate: string | null;
  nextFollowUpDate: string | null;
  notes: string | null;
  tags: string[];
  source: ApplicationSource;
  createdAt: string;
  updatedAt: string;
  archivedAt: string | null;
}

export type ApplicationInput = Omit<Application, 'id' | 'createdAt' | 'updatedAt' | 'archivedAt'>;

export interface StatusHistoryEntry {
  id: number;
  fromStatus: ApplicationStatus | null;
  toStatus: ApplicationStatus;
  changedAt: string;
}

export interface Interview {
  id: number;
  applicationId: number;
  type: InterviewType;
  scheduledAt: string;
  notes: string | null;
  outcome: string | null;
}

export interface UpcomingInterview {
  id: number;
  applicationId: number;
  company: string;
  roleTitle: string;
  type: InterviewType;
  scheduledAt: string;
}

export type InterviewInput = Omit<Interview, 'id' | 'applicationId'>;

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface Stats {
  total: number;
  byStatus: Record<ApplicationStatus, number>;
}

export interface Resume {
  id: number;
  originalFilename: string;
  sizeBytes: number;
  sha256: string;
  parsedAt: string;
  primary: boolean;
  createdAt: string;
  skills: string[];
  estimatedYearsExperience: number | null;
  education: string[];
}

export interface ResumeDetail extends Omit<Resume, 'skills' | 'estimatedYearsExperience' | 'education'> {
  parsed: {
    sections: Record<string, string[]>;
    skills: string[];
    estimatedYearsExperience: number | null;
    education: string[];
    contactStrippedPreview: string;
  };
}

export interface ResumeAnalysis {
  id: number;
  resumeId: number;
  overallScore: number;
  atsScore: number;
  summary: string;
  skillsDetected: string[];
  experienceYears: number | null;
  sectionFeedback: { summary: string; experience: string; education: string; skills: string; projects: string };
  improvementSuggestions: string[];
  jobMatch: { score: number; matchedSkills: string[]; missingSkills: string[]; verdict: string } | null;
  subScores: { impact: number; clarity: number; keywords: number; formattingAts: number; structure: number };
  strengths: string[];
  weaknesses: string[];
  suggestions: { originalBullet: string; rewrittenBullet: string; reason: string }[];
  missingKeywords: string[];
  targetRole: string | null;
  promptVersion: string;
  model: string;
  inputTokens: number;
  outputTokens: number;
  latencyMs: number;
  cached: boolean;
  createdAt: string;
}

export interface ResumeAnalysisRequest { targetRole?: string; jobDescription?: string; company?: string; applyUrl?: string }

export interface DiscoveredJob {
  id: number; source: string; sourceName: string; title: string; company: string; location: string | null;
  remote: boolean; workArrangement: 'REMOTE' | 'ONSITE' | 'HYBRID'; salaryMin: number | null; salaryMax: number | null;
  description: string; url: string; postedAt: string | null; fetchedAt: string | null;
}
export interface JSearchJob {
  externalId: string; title: string; company: string; location: string | null; remote: boolean;
  workArrangement: 'REMOTE' | 'ONSITE' | 'HYBRID';
  employmentType: string; salaryMin: number | null; salaryMax: number | null; salaryCurrency: string;
  description: string; applyUrl: string | null; logoUrl: string | null; publisher: string;
  postedAt: string | null; highlights: string[]; matchPercent?: number | null;
}
export interface JSearchPageResponse { jobs: JSearchJob[]; page: number; hasMore: boolean; nextCursor: string | null; fetchedAt: string }
export interface JSearchParams {
  q: string; location?: string; remote?: boolean; workArrangement?: 'REMOTE' | 'ONSITE' | 'HYBRID'; employmentType?: string; datePosted?: string;
  minSalary?: number; maxSalary?: number; company?: string; experienceLevel?: string; country?: string; cursor?: string; page?: number;
}
export interface JobSource { key: string; name: string; enabled: boolean; credentialsRequired: boolean; attributionUrl: string }
export type SavedSearchFrequency = 'NEVER' | 'DAILY' | 'WEEKLY';
export interface SavedSearch {
  id: number; name: string; keywords: string | null; location: string | null; remote: boolean | null;
  minSalary: number | null; frequency: SavedSearchFrequency; createdAt: string; updatedAt: string;
}
export interface SavedSearchInput {
  name: string; keywords?: string; location?: string; remote?: boolean | null; minSalary?: number | null;
  frequency: SavedSearchFrequency;
}
export interface JobSearchParams { q?: string; location?: string; remote?: boolean | null; minSalary?: number | null; page?: number; size?: number }

export type RemotePreference = 'ANY' | 'REMOTE_ONLY' | 'ONSITE_ONLY';
export type ExperienceLevelPreference = 'ANY' | 'ENTRY_LEVEL' | 'UNDER_3_YEARS' | 'OVER_3_YEARS';
export type RecommendationFrequency = 'NEVER' | 'DAILY' | 'WEEKLY';
export interface MatchPreferences {
  preferredLocation: string | null; remotePreference: RemotePreference; minSalary: number | null;
  preferredRoles: string[]; preferredSkills: string[]; experienceLevel: ExperienceLevelPreference;
  minimumMatchScore: number; recommendationFrequency: RecommendationFrequency; updatedAt: string | null;
}
export interface MatchBreakdown {
  skills: number; seniority: number; location: number; salary: number;
  skillsWeight: number; seniorityWeight: number; locationWeight: number; salaryWeight: number;
}
export interface JobMatch {
  id: number; jobId: number; score: number; breakdown: MatchBreakdown; matchedSkills: string[];
  missingSkills: string[]; explanation: string; job: DiscoveredJob; computedAt: string;
}

export interface RecommendationHistory {
  id: number; jobId: number; title: string; company: string; location: string | null; url: string;
  matchScore: number; frequency: 'DAILY' | 'WEEKLY'; deliveryStatus: 'PENDING' | 'PROCESSING' | 'SENT' | 'FAILED' | null;
  queuedAt: string;
}
export interface CareerGuidanceAction { title: string; action: string; reason: string; timeframe: string; resumeEvidence: string }
export interface CareerGuidanceSkill { skill: string; reason: string; practice: string }
export interface CareerGuidanceReport {
  careerSummary: string; nextActions: CareerGuidanceAction[]; skillRoadmap: CareerGuidanceSkill[];
  applicationStrategy: string[]; interviewPlan: string[]; questionsToReflectOn: string[];
}
export interface CareerGuidanceResponse {
  id: number; resumeId: number; targetRole: string; report: CareerGuidanceReport; model: string;
  inputTokens: number; outputTokens: number; latencyMs: number; cached: boolean; demoMode: boolean; createdAt: string;
}
export interface NotificationPreferences {
  digestEnabled: boolean; welcomeEmail: boolean; applicationActivity: boolean; resumeActivity: boolean;
  followUpReminders: boolean; interviewReminders: boolean; weeklySummary: boolean; strongMatches: boolean;
  newLoginAlerts: boolean; passwordChangeAlerts: boolean; updatedAt: string | null;
}
export interface GmailConnectionStatus { connected: boolean; lastSyncAt: string | null }
export interface EmailStatusSuggestion {
  id: number; applicationId: number; company: string; suggestedStatus: ApplicationStatus; ruleReason: string; createdAt: string;
}
export interface InterviewQuestion {
  category: string; question: string; sampleAnswer: string; resumeEvidence: string; rubric: string[];
}
export interface InterviewPreparation {
  id: number; applicationId: number; resumeId: number; promptVersion: string; model: string;
  inputTokens: number; outputTokens: number; cached: boolean;
  report: { questions: InterviewQuestion[]; companyTalkingPoints: string[]; questionsToAsk: string[] };
  createdAt: string;
}
export interface MockInterviewAnswer {
  questionIndex: number; question: string; answer: string; score: number;
  feedback: { score: number; feedback: string; rubricFeedback: string[] }; createdAt: string;
}
export interface MockInterviewSession {
  id: number; preparationId: number; status: 'OPEN' | 'COMPLETED'; startedAt: string;
  completedAt: string | null; totalScore: number | null; answers: MockInterviewAnswer[];
}
export interface AnalyticsResponse {
  funnel: { applied: number; screening: number; interview: number; offers: number; responseRatePercent: number };
  timeInStage: { status: string; averageDays: number; sampleCount: number }[];
  sourceEffectiveness: { source: string; applications: number; responses: number; offers: number; responseRatePercent: number }[];
  weeklyVelocity: { weekStart: string; applications: number }[];
  skillGaps: { skill: string; mentions: number }[];
  generatedAt: string;
}

export interface ApiErrorBody {
  timestamp: string;
  status: number;
  message: string;
  fieldErrors: { field: string; message: string }[];
}

export interface ListParams {
  q?: string;
  status?: ApplicationStatus | '';
  sort?: string;
  page?: number;
  size?: number;
}
