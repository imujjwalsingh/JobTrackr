// Mirrors the backend DTOs (see Swagger UI at /swagger-ui.html).

export const STAGES = ["WISHLIST", "APPLIED", "ASSESSMENT", "INTERVIEWING", "OFFER", "REJECTED", "GHOSTED"] as const;
export type Stage = (typeof STAGES)[number];

export const SOURCES = ["LINKEDIN", "NAUKRI", "REFERRAL", "CAREERS_PAGE", "OTHER"] as const;
export type Source = (typeof SOURCES)[number];

export interface User {
  id: string;
  email: string;
  name: string;
  createdAt: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresAt: string;
  user: User;
}

export interface Application {
  id: string;
  company: string;
  role: string;
  jobUrl: string | null;
  location: string | null;
  source: Source;
  stage: Stage;
  allowedNextStages: Stage[];
  salaryMin: number | null;
  salaryMax: number | null;
  salaryCurrency: string | null;
  referralContact: string | null;
  appliedOn: string | null;
  notes: string | null;
  jobDescriptionId: string | null;
  resumeVersionId: string | null;
  stageChangedAt: string;
  version: number;
  createdAt: string;
  updatedAt: string;
}

export interface ApplicationInput {
  company: string;
  role: string;
  jobUrl?: string | null;
  location?: string | null;
  source: Source;
  stage?: Stage;
  salaryMin?: number | null;
  salaryMax?: number | null;
  salaryCurrency?: string | null;
  referralContact?: string | null;
  appliedOn?: string | null;
  notes?: string | null;
  jobDescriptionId?: string | null;
  resumeVersionId?: string | null;
  version?: number;
}

export interface BoardColumn {
  stage: Stage;
  applications: Application[];
}

export interface StageHistoryEntry {
  id: string;
  fromStage: Stage | null;
  toStage: Stage;
  note: string | null;
  changedAt: string;
}

export type JdStatus = "PENDING" | "PROCESSING" | "READY" | "FAILED";

export interface Requirement {
  id: string;
  category: "SKILL" | "RESPONSIBILITY";
  priority: "REQUIRED" | "NICE_TO_HAVE";
  text: string;
  skill: string | null;
}

export interface JobDescription {
  id: string;
  status: JdStatus;
  failureReason: string | null;
  sourceUrl: string | null;
  roleTitle: string | null;
  company: string | null;
  location: string | null;
  minYearsExperience: number | null;
  extractedBy: string | null;
  rawText: string | null;
  requirements: Requirement[];
  createdAt: string;
  processedAt: string | null;
}

export type VersionStatus = "PROCESSING" | "READY" | "FAILED";

export interface ResumeVersionSummary {
  id: string;
  resumeId: string;
  versionNumber: number;
  label: string;
  parentVersionId: string | null;
  status: VersionStatus;
  createdAt: string;
}

export interface Resume {
  id: string;
  name: string;
  sourceFormat: "LATEX";
  createdAt: string;
  versions: ResumeVersionSummary[];
}

export interface ResumeChunk {
  id: string;
  position: number;
  section: string;
  kind: "BULLET" | "SKILLS" | "ENTRY" | "TEXT";
  text: string;
}

export interface ResumeVersion extends ResumeVersionSummary {
  failureReason: string | null;
  chunks: ResumeChunk[];
}

export type MatchStatus = "PENDING" | "PROCESSING" | "DONE" | "FAILED";
export type RequirementStatus = "MATCHED" | "UNDERSOLD" | "WEAK" | "MISSING";
export type SuggestionStatus = "PENDING" | "ACCEPTED" | "REJECTED" | "BLOCKED";

export interface RequirementMatch {
  requirementId: string;
  text: string;
  skill: boolean;
  required: boolean;
  status: RequirementStatus;
  similarity: number;
  evidenceChunkId: string | null;
  evidenceText: string | null;
  keywordMatch: boolean;
}

export interface Suggestion {
  id: string;
  chunkId: string;
  originalText: string;
  suggestedText: string;
  reason: string | null;
  targetRequirements: string | null;
  status: SuggestionStatus;
  guardReason: string | null;
  decidedAt: string | null;
}

export interface MatchReport {
  id: string;
  status: MatchStatus;
  failureReason: string | null;
  jobDescriptionId: string;
  resumeVersionId: string;
  applicationId: string | null;
  overallScore: number | null;
  breakdown: { skills: number | null; experience: number | null; keywords: number | null };
  missingSkills: string[];
  undersoldSkills: string[];
  requirements: RequirementMatch[];
  suggestions: Suggestion[];
  rewriteNote: string | null;
  tailoredVersionId: string | null;
  createdAt: string;
  completedAt: string | null;
}

export interface MatchReportSummary {
  id: string;
  status: MatchStatus;
  overallScore: number | null;
  jobDescriptionId: string;
  resumeVersionId: string;
  applicationId: string | null;
  tailoredVersionId: string | null;
  createdAt: string;
}

export interface FollowUp {
  applicationId: string;
  company: string;
  role: string;
  appliedOn: string | null;
  daysWaiting: number;
  reminderSent: boolean;
}

export interface Insights {
  summary: {
    totalApplications: number;
    byStage: Partial<Record<Stage, number>>;
    applied: number;
    responses: number;
    callbacks: number;
    offers: number;
    responseRate: number;
    callbackRate: number;
  };
  bySource: { source: Source; applied: number; responses: number; callbacks: number; responseRate: number; callbackRate: number }[];
  byResumeVersion: { resumeVersionId: string; resumeName: string; versionNumber: number; label: string; applied: number; callbacks: number; callbackRate: number }[];
  topSkills: { skill: string; jobDescriptions: number; requiredIn: number }[];
  funnel: { step: string; count: number; conversionFromPrevious: number }[];
}
