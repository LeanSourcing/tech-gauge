import type {
  CompetencyResult,
  EvaluationScore,
  Evaluator,
  InterviewerProgress,
  Recommendation,
} from '../evaluation/types'

/** The engineering role with its seniority level, by their current names (RPT P7). */
export interface ReportedRole {
  id: number
  name: string
  seniorityLevel: string
}

/** A question of the interview as the report shows it: its place and title, and the interviewer's score; never a note. */
export interface ReportQuestionScore {
  questionId: number
  number: number
  title: string
  score: number | null
  notAsked: boolean
}

/** A submitted evaluation in the report, without the interviewer's question notes (RPT P2). */
export interface ReportEvaluation {
  id: number
  interviewer: Evaluator
  recommendation: Recommendation
  generalFeedback: string
  strengths: string | null
  weaknesses: string | null
  scores: EvaluationScore[]
  questions: ReportQuestionScore[]
  overallScore: number
  submittedAt: string
}

/**
 * The report of a completed interview (RPT P1), for HR and the interview's hiring managers. While `complete` is false
 * an interviewer has not submitted, and the results are provisional.
 */
export interface InterviewReport {
  interviewId: number
  candidate: { id: number; fullName: string }
  engineeringRole: ReportedRole
  templateName: string
  templateVersion: number
  scheduledAt: string | null
  durationMinutes: number
  complete: boolean
  interviewers: InterviewerProgress[]
  competencies: CompetencyResult[]
  /** Null without a submitted evaluation. */
  overallScore: number | null
  /** Null without a submitted evaluation. */
  mandatoryThresholdsMet: boolean | null
  evaluations: ReportEvaluation[]
  /** The final human decision; null until one of the interview's hiring managers records it (RPT H7). */
  hiringDecision: HiringDecision | null
  /** Whether the caller may record the decision now: one of the interview's hiring managers, while none is recorded. */
  canRecordDecision: boolean
}

/** The final hiring decision, made by a hiring manager and never by the scores (RPT H1). */
export type HiringDecisionChoice = 'HIRE' | 'NO_HIRE'

export const HIRING_DECISIONS: readonly { value: HiringDecisionChoice; label: string }[] = [
  { value: 'HIRE', label: 'Hire' },
  { value: 'NO_HIRE', label: 'Do not hire' },
]

export const HIRING_DECISION_LABELS: Record<HiringDecisionChoice, string> = { HIRE: 'Hire', NO_HIRE: 'Do not hire' }

/** As the backend's limit. */
export const DECISION_REASON_MAX_LENGTH = 4000

/** A recorded decision, final once recorded (H4); the hiring manager is named even after leaving the interview. */
export interface HiringDecision {
  decision: HiringDecisionChoice
  reason: string
  decidedBy: { id: number; firstName: string; lastName: string }
  decidedAt: string
}

export interface RecordHiringDecisionRequest {
  decision: HiringDecisionChoice
  reason: string
}

/** The form's checks, as the backend's: a decision, and a reason with visible text and at most 4000 characters. */
export function decisionErrors(decision: string, reason: string): Record<string, string> {
  const found: Record<string, string> = {}
  if (!HIRING_DECISIONS.some((option) => option.value === decision)) {
    found.decision = 'Choose Hire or Do not hire.'
  }
  if (reason.trim() === '') {
    found.reason = 'Give the reason for your decision.'
  } else if (reason.length > DECISION_REASON_MAX_LENGTH) {
    found.reason = `Use at most ${DECISION_REASON_MAX_LENGTH} characters (${reason.length} now).`
  }
  return found
}

/** A report in the hiring manager's list. */
export interface ReportSummary {
  interviewId: number
  candidate: { id: number; fullName: string }
  engineeringRole: ReportedRole
  templateName: string
  scheduledAt: string | null
  interviewers: number
  submittedEvaluations: number
  /** Null while it is not recorded. */
  hiringDecision: HiringDecisionChoice | null
}

/** Newest first unless `direction` is ASC. */
export interface ReportQuery {
  direction?: 'ASC'
  page?: number
}

/** "1 of 2 submitted". */
export function submittedText(report: Pick<ReportSummary, 'interviewers' | 'submittedEvaluations'>): string {
  return `${report.submittedEvaluations} of ${report.interviewers} submitted`
}

/**
 * What the report pages say to a hiring manager when the backend does not find the report: the same words for every
 * interview the user may not see, unlike the backend's message, which names the ID.
 */
export const NOT_FOUND_FOR_HIRING_MANAGER = "This report was not found, or you are not one of the interview's hiring managers."
