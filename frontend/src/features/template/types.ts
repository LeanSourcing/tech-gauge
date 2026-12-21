import type { Option } from '../../shared/api/options'
import type { CompetencyCategory } from '../../shared/domain/competencyCategory'
import type { LifecycleStatus } from '../../shared/domain/lifecycleStatus'
import type { QuestionDifficulty, QuestionType } from '../../shared/domain/questionMetadata'

export type { Option, Options } from '../../shared/api/options'

/** `TemplateStatus` from the backend: the same lifecycle as questions. */
export type TemplateStatus = LifecycleStatus

/** `EngineeringRoleReference`: `active` is false when the role was deactivated after it was selected. */
export interface EngineeringRoleReference {
  id: number
  name: string
  seniorityLevelId: number
  defaultDurationMinutes: number
  active: boolean
}

export interface SeniorityLevelReference {
  id: number
  code: string
  name: string
  displayOrder: number
  active: boolean
}

export interface CompetencyReference {
  id: number
  name: string
  category: CompetencyCategory
  active: boolean
}

/** `InterviewTemplateSummaryResponse`: a template in the list. The seniority level is the role's. */
export interface InterviewTemplateSummary {
  id: number
  name: string
  engineeringRole: EngineeringRoleReference
  seniorityLevel: SeniorityLevelReference
  durationMinutes: number
  status: TemplateStatus
  competencyCount: number
  questionCount: number
  version: number
  createdAt: string
  updatedAt: string
}

/** `TemplateCompetencyResponse`. Scores use the 1-5 scale. */
export interface TemplateCompetency {
  competency: CompetencyReference
  weight: number
  mandatory: boolean
  minimumScore: number | null
  /** The template's questions of this competency. */
  questionCount: number
}

/** `TemplateQuestionResponse`: metadata only; the template never shows the question's content. */
export interface TemplateQuestion {
  questionId: number
  title: string
  competency: CompetencyReference
  /** False when the question's competency was later removed from the template, or the question was moved. */
  competencyInTemplate: boolean
  type: QuestionType
  difficulty: QuestionDifficulty
  estimatedDurationMinutes: number
  status: LifecycleStatus
  questionVersionId: number
  /** The version the template uses. */
  versionNumber: number
  currentVersionNumber: number
  /** Sent as `questionVersionId` to take the newest version. */
  currentQuestionVersionId: number
  newerVersionAvailable: boolean
  allocatedDurationMinutes: number | null
}

/** `InterviewTemplateResponse`: the details, with competencies and questions in display order. */
export interface InterviewTemplate extends InterviewTemplateSummary {
  description: string | null
  totalWeight: number
  totalAllocatedMinutes: number
  competencies: TemplateCompetency[]
  questions: TemplateQuestion[]
  /** What prevents activation; always empty for an archived template. */
  activationIssues: string[]
}

export interface InterviewTemplateQuery {
  search?: string
  engineeringRoleId?: string
  seniorityLevelId?: string
  status?: TemplateStatus
  /** Starts at 0. */
  page: number
}

/** `CreateInterviewTemplateRequest`. Without a duration, the role's default is used. */
export interface CreateInterviewTemplateRequest {
  name: string
  description: string | null
  engineeringRoleId: number
  durationMinutes: number | null
}

/** `UpdateInterviewTemplateRequest`: the template's own fields; the duration is required. */
export interface UpdateInterviewTemplateRequest {
  name: string
  description: string | null
  engineeringRoleId: number
  durationMinutes: number
  version: number
}

/** `TemplateCompetencyRequest`: `minimumScore` only for mandatory competencies. */
export interface TemplateCompetencyRequest {
  competencyId: number
  weight: number
  mandatory: boolean
  minimumScore: number | null
}

/** The whole competency set; the list order is the display order. */
export interface ReplaceTemplateCompetenciesRequest {
  competencies: TemplateCompetencyRequest[]
  version: number
}

/**
 * `TemplateQuestionRequest`. Without `questionVersionId`, a question already in the template keeps its version and a
 * new one gets the current version; `currentQuestionVersionId` takes the newest version.
 */
export interface TemplateQuestionRequest {
  questionId: number
  questionVersionId: number | null
  allocatedDurationMinutes: number | null
}

/** The whole question list; the list order is the interview order. */
export interface ReplaceTemplateQuestionsRequest {
  questions: TemplateQuestionRequest[]
  version: number
}

export interface ChangeTemplateStatusRequest {
  status: TemplateStatus
  version: number
}

/** An engineering role to choose for a template, with what the form shows about it. */
export interface EngineeringRoleOption extends Option {
  seniorityLevelName: string
  defaultDurationMinutes: number
  active: boolean
}

export interface SeniorityLevelOption extends Option {
  active: boolean
}

/** An active competency to add to a template. */
export interface CompetencyOption extends Option {
  category: CompetencyCategory
}

/** An active question that can be added to a template: the question bank's list item, without content. */
export interface QuestionCandidate {
  id: number
  title: string
  competency: CompetencyReference
  type: QuestionType
  difficulty: QuestionDifficulty
  estimatedDurationMinutes: number
  currentVersionNumber: number
}

export interface QuestionCandidateQuery {
  competencyId: number
  /** Only questions suitable for this seniority level. */
  seniorityLevelId?: number
  search?: string
  /** Starts at 0. */
  page: number
}

/** The backend's limits (`api-design.md` §5.7). */
export const NAME_MAX_LENGTH = 100
export const DESCRIPTION_MAX_LENGTH = 2000
export const DURATION_MIN = 15
export const DURATION_MAX = 480
export const REQUIRED_TOTAL_WEIGHT = 100
export const MAX_COMPETENCIES = 50
export const MAX_QUESTIONS = 50
export const ALLOCATED_MINUTES_MIN = 1
export const ALLOCATED_MINUTES_MAX = 120
export const SCORES = [1, 2, 3, 4, 5] as const
