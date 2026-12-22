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
  /** Null for a draft. */
  submittedAt: string | null
  version: number
  createdAt: string
  updatedAt: string
}

/** Replaces the whole draft: omitted fields and competencies are cleared; blank texts are stored as none. */
export interface UpdateEvaluationRequest {
  recommendation: Recommendation | null
  generalFeedback: string | null
  strengths: string | null
  weaknesses: string | null
  scores: { competencyId: number; score: number | null; evidence: string | null }[]
  version: number
}

/** A competency as the form shows it; `summary` describes its weight and threshold. */
export interface EvaluatedCompetency {
  competencyId: number
  name: string
  summary?: string
}

/** The lengths allowed by the backend (migration 015). */
export const LIMITS = { generalFeedback: 4000, strengths: 2000, weaknesses: 2000, evidence: 2000 } as const

export const MIN_SCORE = 1
export const MAX_SCORE = 5

/** What the form edits: empty strings for no text, null for no score. */
export interface EvaluationDraft {
  recommendation: Recommendation | ''
  generalFeedback: string
  strengths: string
  weaknesses: string
  scores: { competencyId: number; score: number | null; evidence: string }[]
}

/** The form's content for an evaluation, one score per competency in the given order. */
export function draftOf(evaluation: Evaluation, competencies: readonly EvaluatedCompetency[]): EvaluationDraft {
  const saved = new Map(evaluation.scores.map((score) => [score.competencyId, score]))
  return {
    recommendation: evaluation.recommendation ?? '',
    generalFeedback: evaluation.generalFeedback ?? '',
    strengths: evaluation.strengths ?? '',
    weaknesses: evaluation.weaknesses ?? '',
    scores: competencies.map(({ competencyId }) => ({
      competencyId,
      score: saved.get(competencyId)?.score ?? null,
      evidence: saved.get(competencyId)?.evidence ?? '',
    })),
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
    scores: draft.scores.map(({ competencyId, score, evidence }) => ({ competencyId, score, evidence: text(evidence) })),
    version,
  }
}

/** Whether saving the draft would change the evaluation; differences in surrounding spaces do not count. */
export function sameContent(first: EvaluationDraft, second: EvaluationDraft): boolean {
  return JSON.stringify(requestOf(first, 0)) === JSON.stringify(requestOf(second, 0))
}

/**
 * What the draft still needs before it can be submitted, as the backend checks it (E3): a score for every competency,
 * a recommendation and general feedback. Only a help for the interviewer; the backend decides.
 */
export function missingForSubmission(draft: EvaluationDraft, competencies: readonly EvaluatedCompetency[]): string[] {
  const unscored = competencies.filter(
    ({ competencyId }) => draft.scores.find((score) => score.competencyId === competencyId)?.score == null,
  )
  return [
    ...unscored.map(({ name }) => `a score for ${name}`),
    ...(draft.recommendation === '' ? ['a recommendation'] : []),
    ...(text(draft.generalFeedback) === null ? ['general feedback'] : []),
  ]
}

/** The form field that shows a backend error path such as `scores[2].evidence`, or null when the form has none. */
export function formField(path: string, draft: EvaluationDraft): string | null {
  const score = /^scores\[(\d+)]\.(score|evidence)$/.exec(path)
  if (score) {
    const competency = draft.scores[Number(score[1])]
    return competency ? `scores.${competency.competencyId}.${score[2]}` : null
  }
  return ['recommendation', 'generalFeedback', 'strengths', 'weaknesses'].includes(path) ? path : null
}
