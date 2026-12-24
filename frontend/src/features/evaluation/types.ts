/** The types of the evaluation endpoints (`api-design.md` §5.11) and the rules of the interviewer's form (E3). */

export const RECOMMENDATIONS = ['STRONG_YES', 'YES', 'MIXED', 'NO', 'STRONG_NO'] as const
/** An interviewer's recommendation. It informs the hiring decision, which people make; it never decides it. */
export type Recommendation = (typeof RECOMMENDATIONS)[number]

export const RECOMMENDATION_LABELS: Record<Recommendation, string> = {
  STRONG_YES: 'Strong yes',
  YES: 'Yes',
  MIXED: 'Mixed',
  NO: 'No',
  STRONG_NO: 'Strong no',
}

export type EvaluationStatus = 'DRAFT' | 'SUBMITTED'

/** One competency of the interview, with what was entered so far (null when nothing). */
export interface EvaluationScore {
  competencyId: number
  score: number | null
  evidence: string | null
}

/** The interviewer's mark of a question (EVA-09): the scores of a competency's questions give its score (D1). */
export interface QuestionAssessment {
  questionId: number
  score: number | null
  notAsked: boolean
  note: string | null
}

/** The caller's own evaluation. `scores` has one entry per competency of the interview, in the interview's order. */
export interface Evaluation {
  id: number
  interviewId: number
  status: EvaluationStatus
  recommendation: Recommendation | null
  generalFeedback: string | null
  strengths: string | null
  weaknesses: string | null
  scores: EvaluationScore[]
  /** One per question of the interview, in its order. */
  questions: QuestionAssessment[]
  /** Null for a draft. */
  submittedAt: string | null
  version: number
  createdAt: string
  updatedAt: string
}

/** Replaces the whole draft: omitted fields, competencies and questions are cleared; blank texts are stored as none. */
export interface UpdateEvaluationRequest {
  recommendation: Recommendation | null
  generalFeedback: string | null
  strengths: string | null
  weaknesses: string | null
  scores: { competencyId: number; score: number | null; evidence: string | null }[]
  questions: QuestionAssessment[]
  version: number
}

/** A competency as the form shows it; `summary` describes its weight and threshold. */
export interface EvaluatedCompetency {
  competencyId: number
  name: string
  summary?: string
  /** Whether the interview has questions of the competency: its score is then calculated from their scores (D1, D6). */
  calculated: boolean
}

/** The lengths allowed by the backend (migration 015). */
export const LIMITS = { generalFeedback: 4000, strengths: 2000, weaknesses: 2000, evidence: 2000, note: 2000 } as const

/** The score scale (`requirements.md` §4.8). */
export const SCORES = [1, 2, 3, 4, 5] as const
export type Score = (typeof SCORES)[number]

/** What the form edits: empty strings for no text, null for no score. */
export interface EvaluationDraft {
  recommendation: Recommendation | ''
  generalFeedback: string
  strengths: string
  weaknesses: string
  /** The score of a calculated competency is the backend's calculation as last saved, and is never sent (D10). */
  scores: { competencyId: number; score: number | null; evidence: string; calculated: boolean }[]
  /** One mark per question of the interview, in its order (R3); their scores give the competency scores (D1). */
  questions: QuestionMarkDraft[]
}

/** A question's mark as the form edits it: "Not asked" excludes a score, which the form's single choice ensures. */
export interface QuestionMarkDraft {
  questionId: number
  score: number | null
  notAsked: boolean
  note: string
}

/** A question of the workspace as the evaluation needs it: its place, title and competency. */
export interface EvaluatedQuestion {
  questionId: number
  number: number
  title: string
  competencyId: number
}

/** The form's content for an evaluation, one score per competency in the given order. */
export function draftOf(evaluation: Evaluation, competencies: readonly EvaluatedCompetency[]): EvaluationDraft {
  const saved = new Map(evaluation.scores.map((score) => [score.competencyId, score]))
  return {
    recommendation: evaluation.recommendation ?? '',
    generalFeedback: evaluation.generalFeedback ?? '',
    strengths: evaluation.strengths ?? '',
    weaknesses: evaluation.weaknesses ?? '',
    scores: competencies.map(({ competencyId, calculated }) => ({
      competencyId,
      calculated,
      score: saved.get(competencyId)?.score ?? null,
      evidence: saved.get(competencyId)?.evidence ?? '',
    })),
    questions: evaluation.questions.map(({ questionId, score, notAsked, note }) => ({ questionId, score, notAsked, note: note ?? '' })),
  }
}

function text(value: string): string | null {
  const stripped = value.trim()
  return stripped === '' ? null : stripped
}

/** The request that saves the draft; texts as the backend stores them (stripped, blank as none). */
export function requestOf(draft: EvaluationDraft, version: number): UpdateEvaluationRequest {
  return {
    recommendation: draft.recommendation === '' ? null : draft.recommendation,
    generalFeedback: text(draft.generalFeedback),
    strengths: text(draft.strengths),
    weaknesses: text(draft.weaknesses),
    scores: draft.scores.map(({ competencyId, score, evidence, calculated }) => ({
      competencyId,
      score: calculated ? null : score,
      evidence: text(evidence),
    })),
    // Only the marked ones, as the backend keeps them
    questions: draft.questions.filter(isMarked).map(({ questionId, score, notAsked, note }) => ({ questionId, score, notAsked, note: text(note) })),
    version,
  }
}

/** Whether a question has a mark that is saved: a score, "Not asked" or a note. */
export function isMarked(mark: QuestionMarkDraft): boolean {
  return mark.score !== null || mark.notAsked || text(mark.note) !== null
}

/** Whether saving the draft would change the evaluation; differences in surrounding spaces do not count. */
export function sameContent(first: EvaluationDraft, second: EvaluationDraft): boolean {
  return JSON.stringify(requestOf(first, 0)) === JSON.stringify(requestOf(second, 0))
}

/** Something a draft still needs before it can be submitted, with the step that shows it, when there is one. */
export interface MissingItem {
  label: string
  step: number | 'others' | null
}

function questionsLabel(count: number, of: string): string {
  return `a score or "Not asked" for ${count === 1 ? '1 question' : `${count} questions`} ${of}`
}

/**
 * What the draft still needs before it can be submitted, as the backend checks it (D5): every question scored or not
 * asked, a scored question for every competency with questions and a score for every competency without, a
 * recommendation and general feedback. It follows the draft's own marks, not the score calculated at the last save
 * (K6). Only a help for the interviewer; the backend decides.
 */
export function missingForSubmission(
  draft: EvaluationDraft,
  competencies: readonly EvaluatedCompetency[],
  questions: readonly EvaluatedQuestion[],
): MissingItem[] {
  const marks = new Map(draft.questions.map((mark) => [mark.questionId, mark]))
  const unmarked = (question: EvaluatedQuestion) => {
    const mark = marks.get(question.questionId)
    return !mark || (mark.score === null && !mark.notAsked)
  }
  const items: MissingItem[] = competencies.flatMap(({ competencyId, name }): MissingItem[] => {
    const own = questions.filter((question) => question.competencyId === competencyId)
    if (own.length === 0) {
      return draft.scores.find((score) => score.competencyId === competencyId)?.score == null ? [{ label: `a score for ${name}`, step: competencyId }] : []
    }
    const open = own.filter(unmarked).length
    if (open > 0) {
      return [{ label: questionsLabel(open, `of ${name}`), step: competencyId }]
    }
    return own.some((question) => marks.get(question.questionId)?.score != null) ? [] : [{ label: `a scored question for ${name}`, step: competencyId }]
  })
  const others = questions.filter((question) => !competencies.some(({ competencyId }) => competencyId === question.competencyId) && unmarked(question))
  return [
    ...items,
    ...(others.length > 0 ? [{ label: questionsLabel(others.length, 'among the other questions'), step: 'others' as const }] : []),
    ...(draft.recommendation === '' ? [{ label: 'a recommendation', step: null }] : []),
    ...(text(draft.generalFeedback) === null ? [{ label: 'general feedback', step: null }] : []),
  ]
}

/** The competency of a form field such as `scores.193.evidence`, or null for other fields. */
export function competencyOfField(field: string): number | null {
  const match = /^scores\.(\d+)\./.exec(field)
  return match ? Number(match[1]) : null
}

/** The question of a form field such as `questions.241.note`, or null for other fields. */
export function questionOfField(field: string): number | null {
  const match = /^questions\.(\d+)\./.exec(field)
  return match ? Number(match[1]) : null
}

/** The form field that shows a backend error path such as `scores[2].evidence`, or null when the form has none. */
export function formField(path: string, draft: EvaluationDraft): string | null {
  const score = /^scores\[(\d+)]\.(score|evidence)$/.exec(path)
  if (score) {
    const competency = draft.scores[Number(score[1])]
    return competency ? `scores.${competency.competencyId}.${score[2]}` : null
  }
  // Indexes count the marked questions only, as sent; the mark is one choice, where a refused score shows
  const mark = /^questions\[(\d+)]\.(score|notAsked|note)$/.exec(path)
  if (mark) {
    const question = draft.questions.filter(isMarked)[Number(mark[1])]
    return question ? `questions.${question.questionId}.${mark[2] === 'note' ? 'note' : 'mark'}` : null
  }
  return ['recommendation', 'generalFeedback', 'strengths', 'weaknesses'].includes(path) ? path : null
}

/** The meaning of each score (`requirements.md` §4.8), from 1 to 5. */
export const SCORE_MEANINGS: Record<Score, string> = {
  1: 'Insufficient knowledge',
  2: 'Below expected level',
  3: 'Meets expected level',
  4: 'Above expected level',
  5: 'Excellent / expert level',
}

/** A score as a label, such as "3 – Meets expected level". */
export function scoreLabel(score: Score): string {
  return `${score} – ${SCORE_MEANINGS[score]}`
}

/**
 * A competency score in words: a calculated one always with its two decimals (3.50, 4.00), as the mean of question
 * scores has no single meaning; one entered by hand with its meaning.
 */
export function competencyScoreLabel(score: number, calculated: boolean): string {
  return calculated || !Number.isInteger(score) ? score.toFixed(2) : scoreLabel(score as Score)
}

/** A question's mark in words, or null when it has none: "Not asked" or the score with its meaning. */
export function markLabel(mark: { score: number | null; notAsked: boolean }): string | null {
  return mark.notAsked ? 'Not asked' : mark.score !== null ? scoreLabel(mark.score as Score) : null
}

/** How far an assigned interviewer is, as HR sees it: never a draft's content. */
export type EvaluationProgress = 'NOT_STARTED' | 'IN_PROGRESS' | 'SUBMITTED'

export const PROGRESS_LABELS: Record<EvaluationProgress, string> = {
  NOT_STARTED: 'Not started',
  IN_PROGRESS: 'In progress',
  SUBMITTED: 'Submitted',
}

export interface Evaluator {
  id: number
  firstName: string
  lastName: string
}

export function evaluatorName(person: Evaluator): string {
  return `${person.firstName} ${person.lastName}`
}

/** An assigned interviewer and how far they are; `submittedAt` only once submitted. */
export interface InterviewerProgress extends Evaluator {
  progress: EvaluationProgress
  submittedAt: string | null
}

/** A submitted evaluation in full, with the interviewer's own overall score (calculated by the backend). */
export interface SubmittedEvaluation {
  id: number
  interviewer: Evaluator
  recommendation: Recommendation
  generalFeedback: string
  strengths: string | null
  weaknesses: string | null
  scores: EvaluationScore[]
  questions: QuestionAssessment[]
  overallScore: number
  submittedAt: string
}

/** One competency with its copied weight and threshold, the submitted scores and the backend's results (S3). */
export interface CompetencyResult {
  competencyId: number
  name: string
  weight: number
  mandatory: boolean
  minimumScore: number | null
  scores: { interviewerId: number; score: number }[]
  /** The mean of the submitted scores; null without any. */
  combinedScore: number | null
  /** Two submitted scores are 2 or more apart. */
  interviewersDisagree: boolean
  /** Null when there is no threshold or no score. */
  thresholdMet: boolean | null
  /** Who scored under the minimum, even when the combined score reaches it. */
  interviewersBelowMinimum: number[]
}

/** HR's view of an interview's evaluations (S1). While `complete` is false, the results are provisional (S4). */
export interface EvaluationResults {
  interviewId: number
  complete: boolean
  interviewers: InterviewerProgress[]
  evaluations: SubmittedEvaluation[]
  competencies: CompetencyResult[]
  /** Null without a submitted evaluation. */
  overallScore: number | null
  /** Null without a submitted evaluation. */
  mandatoryThresholdsMet: boolean | null
}

/** A score from the backend with its two decimals, such as 2.9 as "2.90". Only formatting: nothing is calculated. */
export function formatScore(value: number): string {
  return value.toFixed(2)
}
