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
