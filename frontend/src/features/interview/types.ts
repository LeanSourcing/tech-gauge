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

/**
 * An assigned hiring manager, who reads the interview's report. `available` is false when the user is inactive or lost
 * the HIRING_MANAGER role.
 */
export type HiringManager = Interviewer

/**
 * HR only. `templateName` and `templateVersion` are those of the template when the interview was created. Hiring
 * managers by last name; the list of interviews never has them.
 */
export interface Interview extends InterviewSummary {
  templateVersion: number
  hiringManagers: HiringManager[]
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

/** `InterviewRules` of the backend. */
export const MIN_DURATION_MINUTES = 15
export const MAX_DURATION_MINUTES = 480
export const MAX_INTERVIEWERS = 5
/** `InterviewRules.MAX_HIRING_MANAGERS`. */
export const MAX_HIRING_MANAGERS = 5

/** Hiring managers can be changed in any status but cancelled (RPT P5), also once completed. */
export function canChangeHiringManagers(status: InterviewStatus): boolean {
  return status !== 'CANCELLED'
}

/** Only drafts and scheduled interviews can be edited: time, duration and interviewers. */
export function isEditable(status: InterviewStatus): boolean {
  return status === 'DRAFT' || status === 'SCHEDULED'
}

/** An active template for the application's role (`GET /interviews/template-options`). */
export interface TemplateOption {
  id: number
  name: string
  durationMinutes: number
  version: number
}

/**
 * Interviews are only for applications that are new or in process (I2). The candidate page has the same rule for its
 * "Schedule interview" link (`CandidateDetailsPage`): features do not import each other, and the backend checks again.
 */
export const SCHEDULABLE_APPLICATION_STATUSES: readonly string[] = ['NEW', 'IN_PROCESS']

/**
 * The candidate as the schedule form needs it, from `GET /candidates/{id}`: the name and the applications. The
 * application status stays a string here: the candidate feature owns its values.
 */
export interface CandidateForInterview {
  id: number
  fullName: string
  applications: { id: number; engineeringRole: { id: number; name: string; active: boolean }; status: string }[]
}

/** A new interview is a draft. Without `durationMinutes`, the template's is used. */
export interface CreateInterviewRequest {
  candidateApplicationId: number
  interviewTemplateId: number
  scheduledAt: string | null
  durationMinutes: number
  interviewerIds: number[]
}

/** A null time is cleared, which only a draft allows. */
export interface UpdateInterviewRequest {
  scheduledAt: string | null
  durationMinutes: number
  version: number
}

/** The complete list: users not in it are removed. */
export interface ReplaceInterviewersRequest {
  interviewerIds: number[]
  version: number
}

export interface ReplaceHiringManagersRequest {
  hiringManagerIds: number[]
  version: number
}

/** The browser's time zone, such as "Europe/Copenhagen", named next to the time field. */
export function browserTimeZone(): string {
  return Intl.DateTimeFormat().resolvedOptions().timeZone
}

function twoDigits(value: number): string {
  return String(value).padStart(2, '0')
}

/** An instant as the value of a `datetime-local` field, in the browser's time zone (`YYYY-MM-DDTHH:mm`). */
export function toLocalInput(instant: string | null): string {
  if (instant === null) {
    return ''
  }
  const date = new Date(instant)
  return `${date.getFullYear()}-${twoDigits(date.getMonth() + 1)}-${twoDigits(date.getDate())}T${twoDigits(date.getHours())}:${twoDigits(date.getMinutes())}`
}

const LOCAL_TIME = /^(\d{4})-(\d{2})-(\d{2})T(\d{2}):(\d{2})$/

/**
 * The value of a `datetime-local` field, read in the browser's time zone, as an instant; null when it is not valid,
 * also for a time skipped when the clocks go forward (`Date` would move it an hour on). In the hour that repeats when
 * the clocks go back, the first one is taken.
 */
export function fromLocalInput(value: string): string | null {
  const match = LOCAL_TIME.exec(value)
  if (!match) {
    return null
  }
  const [year, month, day, hours, minutes] = match.slice(1).map(Number)
  if (year < 1900 || year > 9998) {
    return null
  }
  const date = new Date(year, month - 1, day, hours, minutes)
  if (Number.isNaN(date.getTime())) {
    return null
  }
  const instant = date.toISOString()
  // A date that does not exist (31 February) or a skipped time reads back as another value
  return toLocalInput(instant) === value ? instant : null
}

/** The time and duration as typed in the form. */
export interface TimeValues {
  time: string
  duration: string
}

/**
 * The time to send: an unchanged time is sent exactly as it was, so that a time that has passed but was not touched
 * is not refused, and its seconds are kept.
 */
export function timeToSend(values: TimeValues, original: string | null): string | null {
  if (values.time === '') {
    return null
  }
  return values.time === toLocalInput(original) && original !== null ? original : fromLocalInput(values.time)
}

/** The backend's checks of time and duration, before sending. `scheduled`: the interview must keep a time. */
export function timeErrors(values: TimeValues, original: string | null, scheduled: boolean, now: number = Date.now()): Record<string, string> {
  const errors: Record<string, string> = {}
  if (values.time === '') {
    if (scheduled) {
      errors.scheduledAt = 'A scheduled interview needs a time.'
    }
  } else {
    const instant = timeToSend(values, original)
    if (instant === null) {
      errors.scheduledAt = LOCAL_TIME.test(values.time)
        ? 'This time does not exist in your time zone because the clocks change. Choose another time.'
        : 'Enter a date and time.'
    } else if (instant !== original && Date.parse(instant) <= now) {
      errors.scheduledAt = 'Choose a time in the future.'
    }
  }
  const duration = Number(values.duration)
  if (!/^\d+$/.test(values.duration.trim()) || duration < MIN_DURATION_MINUTES || duration > MAX_DURATION_MINUTES) {
    errors.durationMinutes = `Enter a whole number of minutes from ${MIN_DURATION_MINUTES} to ${MAX_DURATION_MINUTES}.`
  }
  return errors
}

/** The backend's checks of the interviewers, before sending. */
export function interviewerErrors(selected: readonly string[], scheduled: boolean): Record<string, string> {
  if (selected.length > MAX_INTERVIEWERS) {
    return { interviewerIds: `Choose at most ${MAX_INTERVIEWERS} interviewers.` }
  }
  if (scheduled && selected.length === 0) {
    return { interviewerIds: 'A scheduled interview needs at least one interviewer.' }
  }
  return {}
}

/** The backend's check of the hiring managers' number, before sending; an empty list is allowed. */
export function hiringManagerErrors(selected: readonly string[]): Record<string, string> {
  return selected.length > MAX_HIRING_MANAGERS ? { hiringManagerIds: `Choose at most ${MAX_HIRING_MANAGERS} hiring managers.` } : {}
}

/** Maps the backend's field paths to the form's fields: `interviewerIds[1]` shows on the interviewer list. */
export function formField(path: string): string | null {
  if (path.startsWith('interviewerIds')) {
    return 'interviewerIds'
  }
  if (path.startsWith('hiringManagerIds')) {
    return 'hiringManagerIds'
  }
  return ['interviewTemplateId', 'scheduledAt', 'durationMinutes'].includes(path) ? path : null
}

/** The statuses interviewers see (I12): drafts and cancelled interviews are left out. */
export const ASSIGNED_STATUSES = ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED'] as const satisfies readonly InterviewStatus[]
export type AssignedStatus = (typeof ASSIGNED_STATUSES)[number]

/** Another interviewer, as interviewers see them: the name only (I14). */
export interface InterviewerName {
  id: number
  firstName: string
  lastName: string
}

/** An interview in "My interviews": no competencies, questions or candidate details beyond the name. */
export interface AssignedInterview {
  id: number
  candidate: CandidateReference
  engineeringRole: EngineeringRoleReference
  templateName: string
  /** Always set: interviewers see only scheduled, started and completed interviews. */
  scheduledAt: string
  durationMinutes: number
  status: AssignedStatus
  interviewers: InterviewerName[]
}

/** `direction`: soonest first (`ASC`, the default) or latest first. */
export interface AssignedInterviewQuery {
  status?: AssignedStatus
  direction?: 'ASC' | 'DESC'
  page?: number
}

/** A question with its full content, as copied into the interview. `rubric` holds the levels for the scores 1 to 5. */
export interface WorkspaceQuestion extends InterviewQuestion {
  questionText: string
  expectedAnswer: string
  rubric: string[]
  practicalScenario: string | null
  followUpQuestions: string[]
}

/** Assigned interviewers only: the interview with the full content of its questions (I15). */
export interface InterviewWorkspace {
  id: number
  candidate: CandidateReference
  engineeringRole: EngineeringRoleReference
  templateName: string
  templateVersion: number
  scheduledAt: string
  durationMinutes: number
  status: AssignedStatus
  interviewers: InterviewerName[]
  competencies: InterviewCompetency[]
  questions: WorkspaceQuestion[]
}

/**
 * The questions grouped by competency, in the competencies' order; within a group, the interview's order. A question
 * whose competency is not listed (the database prevents it) would be shown last rather than lost.
 */
export function questionsByCompetency(workspace: Pick<InterviewWorkspace, 'competencies' | 'questions'>) {
  const groups = workspace.competencies.map((competency) => ({
    competency,
    questions: workspace.questions.filter((question) => question.competencyId === competency.competencyId),
  }))
  const listed = new Set(workspace.competencies.map((competency) => competency.competencyId))
  const others = workspace.questions.filter((question) => !listed.has(question.competencyId))
  return { groups, others }
}

/** The address of a workspace step (W1), relative to the workspace: `overview`, a competency's ID, `others` or `summary`. */
export function stepSearch(step: string | number): string {
  return `?step=${encodeURIComponent(step)}`
}

/** The anchor of a question in the workspace. */
export function questionAnchor(question: Pick<WorkspaceQuestion, 'questionId'>): string {
  return `question-${question.questionId}`
}
