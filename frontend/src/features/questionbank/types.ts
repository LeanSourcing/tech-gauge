import type { Option } from '../../shared/api/options'
import type { BadgeTone } from '../../shared/components/StatusBadge'
import type { CompetencyCategory } from '../../shared/domain/competencyCategory'

export type { Option, Options } from '../../shared/api/options'

/** `QuestionType` from the backend. */
export const QUESTION_TYPES = ['THEORETICAL', 'CODING', 'SYSTEM_DESIGN', 'ARCHITECTURE_DECISION', 'BEHAVIORAL_LEADERSHIP'] as const
export type QuestionType = (typeof QUESTION_TYPES)[number]

export const TYPE_LABELS: Record<QuestionType, string> = {
  THEORETICAL: 'Theoretical',
  CODING: 'Coding',
  SYSTEM_DESIGN: 'System design',
  ARCHITECTURE_DECISION: 'Architecture decision',
  BEHAVIORAL_LEADERSHIP: 'Behavioral and leadership',
}

/** `QuestionDifficulty` from the backend, from easiest to hardest. */
export const DIFFICULTIES = ['BASIC', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'] as const
export type QuestionDifficulty = (typeof DIFFICULTIES)[number]

export const DIFFICULTY_LABELS: Record<QuestionDifficulty, string> = {
  BASIC: 'Basic',
  INTERMEDIATE: 'Intermediate',
  ADVANCED: 'Advanced',
  EXPERT: 'Expert',
}

/** `QuestionStatus` from the backend. */
export const QUESTION_STATUSES = ['DRAFT', 'ACTIVE', 'ARCHIVED'] as const
export type QuestionStatus = (typeof QUESTION_STATUSES)[number]

export const STATUS_LABELS: Record<QuestionStatus, string> = {
  DRAFT: 'Draft',
  ACTIVE: 'Active',
  ARCHIVED: 'Archived',
}

/** How each status is shown as a badge: active is in use, a draft still needs work, archived is no longer used. */
export const STATUS_TONES: Record<QuestionStatus, BadgeTone> = {
  DRAFT: 'warning',
  ACTIVE: 'success',
  ARCHIVED: 'neutral',
}

/** The status changes the backend allows, as offered on the details page. Questions never return to DRAFT. */
export const STATUS_ACTIONS: Record<QuestionStatus, readonly { target: QuestionStatus; label: string }[]> = {
  DRAFT: [
    { target: 'ACTIVE', label: 'Activate' },
    { target: 'ARCHIVED', label: 'Archive' },
  ],
  ACTIVE: [{ target: 'ARCHIVED', label: 'Archive' }],
  ARCHIVED: [{ target: 'ACTIVE', label: 'Reactivate' }],
}

export interface CompetencyReference {
  id: number
  name: string
  category: CompetencyCategory
  /** False when the competency was deactivated after it was selected. */
  active: boolean
}

export interface SeniorityLevelReference {
  id: number
  code: string
  name: string
  displayOrder: number
  active: boolean
}

/** `QuestionSummaryResponse`: a question in the list, without its content. */
export interface QuestionSummary {
  id: number
  title: string
  competency: CompetencyReference
  type: QuestionType
  difficulty: QuestionDifficulty
  estimatedDurationMinutes: number
  /** In display order. */
  seniorityLevels: SeniorityLevelReference[]
  /** Lowercase, in alphabetical order. */
  tags: string[]
  status: QuestionStatus
  currentVersionNumber: number
  version: number
  createdAt: string
  updatedAt: string
}

/** One description per score of the 1-5 evaluation scale. */
export interface QuestionRubric {
  score1: string
  score2: string
  score3: string
  score4: string
  score5: string
}

export const RUBRIC_SCORES = ['score1', 'score2', 'score3', 'score4', 'score5'] as const

/** `QuestionVersionResponse`: the full, immutable content of one version. */
export interface QuestionVersion {
  id: number
  versionNumber: number
  questionText: string
  expectedAnswer: string
  rubric: QuestionRubric
  practicalScenario: string | null
  followUpQuestions: string[]
  createdAt: string
}

/** `QuestionVersionSummaryResponse`: a version in the history, without its content. */
export interface QuestionVersionSummary {
  id: number
  versionNumber: number
  createdAt: string
}

/** `QuestionResponse`: the question with its current content version. */
export interface Question extends QuestionSummary {
  currentVersion: QuestionVersion
}

export interface QuestionQuery {
  search?: string
  competencyId?: string
  seniorityLevelId?: string
  type?: QuestionType
  difficulty?: QuestionDifficulty
  status?: QuestionStatus
  tag?: string
  page: number
}

/** The metadata of a question: edited in place, not versioned. */
export interface QuestionMetadataRequest {
  title: string
  competencyId: number
  type: QuestionType
  difficulty: QuestionDifficulty
  estimatedDurationMinutes: number
  seniorityLevelIds: number[]
  tags: string[]
}

/** `QuestionContentRequest`: the versioned content. */
export interface QuestionContentRequest {
  questionText: string
  expectedAnswer: string
  rubric: QuestionRubric
  practicalScenario: string | null
  followUpQuestions: string[]
}

export interface CreateQuestionRequest extends QuestionMetadataRequest {
  content: QuestionContentRequest
}

export interface UpdateQuestionRequest extends QuestionMetadataRequest {
  version: number
}

/** `version` is the question's version, not a content version number. */
export interface CreateQuestionVersionRequest {
  content: QuestionContentRequest
  version: number
}

export interface ChangeQuestionStatusRequest {
  status: QuestionStatus
  version: number
}

export interface CompetencyOption extends Option {
  category: CompetencyCategory
  active: boolean
}

export interface SeniorityLevelOption extends Option {
  displayOrder: number
  active: boolean
}

/** The backend's limits (`api-design.md` §5.6). */
export const TITLE_MAX_LENGTH = 200
export const QUESTION_TEXT_MAX_LENGTH = 4000
export const EXPECTED_ANSWER_MAX_LENGTH = 8000
export const RUBRIC_LEVEL_MAX_LENGTH = 1000
export const PRACTICAL_SCENARIO_MAX_LENGTH = 4000
export const FOLLOW_UP_MAX_LENGTH = 1000
export const MAX_FOLLOW_UPS = 10
export const DURATION_MIN = 1
export const DURATION_MAX = 120
export const MAX_SENIORITY_LEVELS = 20
export const MAX_TAGS = 10
export const TAG_MAX_LENGTH = 50
/** Words of letters and digits separated by single hyphens; stored in lowercase. */
export const TAG_PATTERN = /^[a-z0-9]+(-[a-z0-9]+)*$/
