import { useState, type ReactNode } from 'react'
import { ApiError, errorMessage } from '../../../shared/api/problem'
import { useAsync } from '../../../shared/hooks/useAsync'
import { getMyEvaluation, startEvaluation } from '../api'
import type { EvaluatedCompetency, EvaluatedQuestion, Evaluation } from '../types'
import { EvaluationContext, type EvaluationState, type StepHref } from './useEvaluation'
import { useEvaluationForm } from './useEvaluationForm'

interface EvaluationProviderProps {
  interviewId: number
  status: 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED'
  competencies: readonly EvaluatedCompetency[]
  questions: readonly EvaluatedQuestion[]
  stepHref: StepHref
  children: ReactNode
}

/**
 * Loads the interviewer's own evaluation of the interview and gives it to every step of the workspace: starting it, the
 * draft with its saves, and the submitted evaluation (EVA-06, W8). Nothing is loaded before the interview starts.
 */
export function EvaluationProvider({ interviewId, status, competencies, questions, stepHref, children }: EvaluationProviderProps) {
  if (status === 'SCHEDULED') {
    return <EvaluationContext value={{ state: { kind: 'waiting' }, competencies, questions, stepHref }}>{children}</EvaluationContext>
  }
  return (
    <OwnEvaluation interviewId={interviewId} competencies={competencies} questions={questions} stepHref={stepHref}>
      {children}
    </OwnEvaluation>
  )
}

function OwnEvaluation({ interviewId, competencies, questions, stepHref, children }: Omit<EvaluationProviderProps, 'status'>) {
  const loaded = useAsync((signal) => getMyEvaluation(interviewId, signal), interviewId)
  // Set by starting and submitting, until the evaluation is loaded again
  const [changed, setChanged] = useState<Evaluation | null>(null)
  const [loads, setLoads] = useState(0)
  const [starting, setStarting] = useState(false)
  const [startError, setStartError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const [started, setStarted] = useState(false)

  function reload() {
    // Loading again mounts the steps again: the start and the submission are no longer news (review of Step 38)
    setStarted(false)
    setNotice(null)
    setChanged(null)
    setLoads((count) => count + 1)
    loaded.reload()
  }

  async function start() {
    setStarting(true)
    setStartError(null)
    try {
      setChanged(await startEvaluation(interviewId))
      setStarted(true)
    } catch (error) {
      setStartError(errorMessage(error))
      if (error instanceof ApiError && error.status === 409) {
        // Perhaps started in another tab or window meanwhile: that one is shown. Otherwise (the interview is no longer
        // in progress, for example) the reason stays next to the button.
        reload()
      }
    } finally {
      setStarting(false)
    }
  }

  const evaluation = changed ?? (loaded.status === 'success' ? loaded.data : undefined)
  if (loaded.status !== 'error' && evaluation?.status === 'DRAFT') {
    return (
      <Draft
        // A new draft after loading again, for example after a stale version
        key={`${evaluation.id}:${loads}`}
        evaluation={evaluation}
        competencies={competencies}
        questions={questions}
        stepHref={stepHref}
        reload={reload}
        started={started}
        onSubmitted={(submitted) => {
          setChanged(submitted)
          setNotice('Evaluation submitted.')
        }}
      >
        {children}
      </Draft>
    )
  }
  const state: EvaluationState =
    loaded.status === 'error'
      ? { kind: 'error', error: loaded.error, retry: reload }
      : evaluation === undefined
        ? { kind: 'loading' }
        : evaluation === null
          ? { kind: 'notStarted', start: () => void start(), starting, startError }
          : { kind: 'submitted', evaluation, notice }
  return <EvaluationContext value={{ state, competencies, questions, stepHref }}>{children}</EvaluationContext>
}

interface DraftProps {
  evaluation: Evaluation
  competencies: readonly EvaluatedCompetency[]
  questions: readonly EvaluatedQuestion[]
  stepHref: StepHref
  reload: () => void
  started: boolean
  onSubmitted: (evaluation: Evaluation) => void
  children: ReactNode
}

/**
 * The draft's state. Its children are mounted again when the evaluation starts, is loaded again or is submitted (the
 * tree changes there, never while typing); the step that the action leaves the interviewer on takes the focus.
 */
function Draft({ evaluation, competencies, questions, stepHref, reload, started, onSubmitted, children }: DraftProps) {
  const form = useEvaluationForm(evaluation, competencies, questions, onSubmitted)
  return <EvaluationContext value={{ state: { kind: 'draft', form, reload, started }, competencies, questions, stepHref }}>{children}</EvaluationContext>
}
