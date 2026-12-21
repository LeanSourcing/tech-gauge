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

/** The backend's limits (`api-design.md` §5.7). */
export const NAME_MAX_LENGTH = 100
export const DESCRIPTION_MAX_LENGTH = 2000
export const DURATION_MIN = 15
export const DURATION_MAX = 480
export const REQUIRED_TOTAL_WEIGHT = 100
