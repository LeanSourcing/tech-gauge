import { createContext, useContext } from 'react'
import type { EvaluatedCompetency, EvaluatedQuestion, Evaluation } from '../types'
import type { EvaluationForm } from './useEvaluationForm'

/** The interviewer's own evaluation of the interview, as every step of the workspace sees it (W8). */
export type EvaluationState =
  /** The interview is scheduled: nothing to evaluate yet, nothing loaded. */
  | { kind: 'waiting' }
  | { kind: 'loading' }
  | { kind: 'error'; error: unknown; retry: () => void }
  | { kind: 'notStarted'; start: () => void; starting: boolean; startError: string | null }
  /** `started`: just started here, so the overview takes the focus and announces it. */
  | { kind: 'draft'; form: EvaluationForm; reload: () => void; started: boolean }
  /** `notice`: just submitted here, so the summary takes the focus and announces it. */
  | { kind: 'submitted'; evaluation: Evaluation; notice: string | null }

/** The address of a competency's step, of the overview, the other questions or the summary; the workspace owns its steps. */
export type StepHref = (step: number | 'overview' | 'others' | 'summary') => string

export interface EvaluationContextValue {
  state: EvaluationState
  competencies: readonly EvaluatedCompetency[]
  /** The interview's questions in its order, for their marks (EVA-10). */
  questions: readonly EvaluatedQuestion[]
  stepHref: StepHref
}

export const EvaluationContext = createContext<EvaluationContextValue | null>(null)

/** The evaluation of the workspace around the caller; only inside `EvaluationProvider`. */
export function useEvaluation(): EvaluationContextValue {
  const value = useContext(EvaluationContext)
  if (!value) {
    throw new Error('useEvaluation is used outside EvaluationProvider.')
  }
  return value
}
