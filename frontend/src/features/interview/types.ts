import type { BadgeTone } from '../../shared/components/StatusBadge'
import type { CompetencyCategory } from '../../shared/domain/competencyCategory'
import type { QuestionDifficulty, QuestionType } from '../../shared/domain/questionMetadata'

/** `InterviewStatus` from the backend. COMPLETED and CANCELLED are final. */
export const INTERVIEW_STATUSES = ['DRAFT', 'SCHEDULED', 'IN_PROGRESS', 'COMPLETED', 'CANCELLED'] as const
export type InterviewStatus = (typeof INTERVIEW_STATUSES)[number]

export const INTERVIEW_STATUS_LABELS: Record<InterviewStatus, string> = {
  DRAFT: 'Draft',
  SCHEDULED: 'Scheduled',
  IN_PROGRESS: 'In progress',
  COMPLETED: 'Completed',
  CANCELLED: 'Cancelled',
}

/** A draft is not planned yet and a cancelled interview did not happen; the text carries the meaning (H7). */
export const INTERVIEW_STATUS_TONES: Record<InterviewStatus, BadgeTone> = {
  DRAFT: 'neutral',
  SCHEDULED: 'success',
  IN_PROGRESS: 'success',
  COMPLETED: 'success',
  CANCELLED: 'neutral',
}

/**
 * The status changes the backend allows (`InterviewStatus`), to offer only those; the backend checks again, for
 * example that a scheduled interview has a time in the future and an interviewer.
 */
export const INTERVIEW_STATUS_CHANGES: Record<InterviewStatus, readonly InterviewStatus[]> = {
  DRAFT: ['SCHEDULED', 'CANCELLED'],
  SCHEDULED: ['IN_PROGRESS', 'CANCELLED'],
  IN_PROGRESS: ['COMPLETED', 'CANCELLED'],
  COMPLETED: [],
  CANCELLED: [],
}

/** The button that moves an interview to the status. */
export const INTERVIEW_STATUS_ACTIONS: Record<Exclude<InterviewStatus, 'DRAFT'>, string> = {
  SCHEDULED: 'Schedule',
  IN_PROGRESS: 'Start',
  COMPLETED: 'Complete',
  CANCELLED: 'Cancel interview',
}

/** Whether a status ends the interview for good; changing to it is confirmed first. */
export function isFinal(status: InterviewStatus): boolean {
  return INTERVIEW_STATUS_CHANGES[status].length === 0
}

/** `CandidateReference`: the name only. */
export interface CandidateReference {
  id: number
  fullName: string
}

/** `EngineeringRoleReference`: `active` is false when the role was deactivated after the interview was created. */
export interface EngineeringRoleReference {
  id: number
  name: string
  seniorityLevelId: number
  defaultDurationMinutes: number
  active: boolean
}

/** An assigned interviewer. `available` is false when the user is inactive or lost the INTERVIEWER role. */
export interface Interviewer {
  id: number
  firstName: string
  lastName: string
  email: string
  available: boolean
}

/** A competency as copied into the interview when it was created. */
export interface InterviewCompetency {
  competencyId: number
  name: string
  category: CompetencyCategory
  weight: number
  mandatory: boolean
  minimumScore: number | null
}

/** A question as copied into the interview, without its content: HR never sees texts, expected answers or rubrics. */
export interface InterviewQuestion {
  questionId: number
  questionVersionId: number
  questionVersionNumber: number
  competencyId: number
  title: string
  type: QuestionType
  difficulty: QuestionDifficulty
  estimatedDurationMinutes: number
  allocatedDurationMinutes: number | null
}

/** An interview in the list: no competencies or questions. Interviewers by last name. */
export interface InterviewSummary {
  id: number
  candidate: CandidateReference
  candidateApplicationId: number
  engineeringRole: EngineeringRoleReference
  templateId: number
  templateName: string
  /** An instant (ISO 8601, UTC); null until it is planned. */
  scheduledAt: string | null
  durationMinutes: number
  status: InterviewStatus
  interviewers: Interviewer[]
  version: number
  createdAt: string
  updatedAt: string
}

/** HR only. `templateName` and `templateVersion` are those of the template when the interview was created. */
export interface Interview extends InterviewSummary {
  templateVersion: number
  competencies: InterviewCompetency[]
  questions: InterviewQuestion[]
}

/** `direction`: soonest first (`ASC`, the default) or latest first; interviews without a time come last in both. */
export interface InterviewQuery {
  status?: InterviewStatus
  candidateId?: number
  interviewerUserId?: number
  /** Instants: `from` inclusive, `to` exclusive. */
  from?: string
  to?: string
  direction?: 'ASC' | 'DESC'
  page?: number
}

/** An active user with the INTERVIEWER role. */
export interface InterviewerOption {
  id: number
  firstName: string
  lastName: string
  email: string
}

export interface ChangeInterviewStatusRequest {
  status: InterviewStatus
  version: number
}

/** A person's name as shown in lists. */
export function fullName(person: { firstName: string; lastName: string }): string {
  return `${person.firstName} ${person.lastName}`
}

const DAY = /^(\d{4})-(\d{2})-(\d{2})$/

/**
 * Whether text from the address is a calendar day (`YYYY-MM-DD`). Years 1900-9998 only: `Date` reads years below 100
 * as 19xx, and the day after 9999-12-31 has a five-digit year.
 */
export function isDay(value: string): boolean {
  const match = DAY.exec(value)
  if (!match) {
    return false
  }
  const [year, month, day] = match.slice(1).map(Number)
  if (year < 1900 || year > 9998) {
    return false
  }
  const date = new Date(Date.UTC(year, month - 1, day))
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
}

/**
 * The start of a calendar day in the browser's time zone, as an instant, for the date filters: the backend filters
 * by instants. `days` moves to a later day, so the end of a range is the start of the day after it.
 */
export function startOfDay(value: string, days = 0): string {
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day + days).toISOString()
}

/**
 * What a draft still needs before it can be scheduled, to explain why Schedule is not offered. The backend checks
 * again, also that the application is new or in process.
 */
export function schedulingIssues(interview: Pick<Interview, 'scheduledAt' | 'interviewers'>, now: number = Date.now()): string[] {
  const issues: string[] = []
  if (interview.scheduledAt === null) {
    issues.push('A time.')
  } else if (Date.parse(interview.scheduledAt) <= now) {
    issues.push('A time in the future: the planned time has passed.')
  }
  if (interview.interviewers.length === 0) {
    issues.push('At least one interviewer.')
  } else if (interview.interviewers.some((interviewer) => !interviewer.available)) {
    issues.push('Interviewers who are all available: replace those who are no longer available.')
  }
  return issues
}
