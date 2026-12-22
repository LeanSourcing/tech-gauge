import { Fragment, useEffect, useRef, useState, type RefObject } from 'react'
import { ApiError, errorMessage } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { RadioGroupField, SelectField, TextAreaField } from '../../../shared/components/FormField'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { getMyEvaluation, startEvaluation } from '../api'
import evaluationStyles from '../evaluation.module.css'
import {
  LIMITS,
  MAX_SCORE,
  MIN_SCORE,
  RECOMMENDATION_LABELS,
  RECOMMENDATIONS,
  type EvaluatedCompetency,
  type Evaluation,
  type Recommendation,
} from '../types'
import { useEvaluationForm } from './useEvaluationForm'

/** The anchor of the section, for the link at the top of the workspace. */
export const EVALUATION_ANCHOR = 'your-evaluation'

interface EvaluationSectionProps {
  interviewId: number
  status: 'SCHEDULED' | 'IN_PROGRESS' | 'COMPLETED'
  competencies: readonly EvaluatedCompetency[]
}

/**
 * The interviewer's own evaluation of the interview, below the workspace (EVA-06): nothing before the interview starts,
 * then a button that starts it, the draft form, and the submitted evaluation, read-only because it is final (E5).
 * Other interviewers' evaluations are never shown (E7), and no score is calculated here.
 */
export function EvaluationSection({ interviewId, status, competencies }: EvaluationSectionProps) {
  const heading = useRef<HTMLHeadingElement>(null)
  return (
    <section aria-labelledby={EVALUATION_ANCHOR} className={evaluationStyles.section}>
      <h2 id={EVALUATION_ANCHOR} ref={heading} tabIndex={-1}>
        Your evaluation
      </h2>
      {status === 'SCHEDULED' ? (
        <p className={styles.muted}>You can evaluate once HR starts the interview.</p>
      ) : (
        <OwnEvaluation interviewId={interviewId} competencies={competencies} heading={heading} />
      )}
    </section>
  )
}

interface OwnEvaluationProps extends Omit<EvaluationSectionProps, 'status'> {
  /** Takes the focus after the submission, which replaces the form and its buttons. */
  heading: RefObject<HTMLHeadingElement | null>
}

function OwnEvaluation({ interviewId, competencies, heading }: OwnEvaluationProps) {
  const loaded = useAsync((signal) => getMyEvaluation(interviewId, signal), interviewId)
  // Set by starting and submitting, until the evaluation is loaded again
  const [changed, setChanged] = useState<Evaluation | null>(null)
  const [loads, setLoads] = useState(0)
  const [starting, setStarting] = useState(false)
  const [startError, setStartError] = useState<string | null>(null)
  const [notice, setNotice] = useState<string | null>(null)

  useEffect(() => {
    if (notice) {
      heading.current?.focus()
    }
  }, [notice, heading])

  function reload() {
    setChanged(null)
    setLoads((count) => count + 1)
    loaded.reload()
  }

  async function start() {
    setStarting(true)
    setStartError(null)
    try {
      setChanged(await startEvaluation(interviewId))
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

  if (loaded.status === 'error') {
    return <ErrorState error={loaded.error} onRetry={reload} />
  }
  const evaluation = changed ?? (loaded.status === 'success' ? loaded.data : undefined)
  if (evaluation === undefined) {
    return <LoadingState label="Loading your evaluation" />
  }
  if (evaluation === null) {
    return (
      <>
        <p>Start your evaluation to score the competencies and record your feedback. You can save a draft and submit it later.</p>
        {startError && (
          <p role="alert" className={styles.error}>
            {startError}
          </p>
        )}
        <p>
          <button type="button" onClick={start} disabled={starting}>
            {starting ? 'Starting…' : 'Start evaluation'}
          </button>
        </p>
      </>
    )
  }
  if (evaluation.status === 'SUBMITTED') {
    return (
      <>
        <LiveStatus message={notice} className={styles.notice} />
        <SubmittedEvaluation evaluation={evaluation} competencies={competencies} />
      </>
    )
  }
  return (
    <EvaluationForm
      key={`${evaluation.id}:${loads}`}
      evaluation={evaluation}
      competencies={competencies}
      onReload={reload}
      onSubmitted={(submitted) => {
        // Unsaved changes were saved first, and the form is replaced: no warning is left
        setChanged(submitted)
        setNotice('Evaluation submitted.')
      }}
    />
  )
}

const SCORE_OPTIONS = [
  { value: '', label: 'No score yet' },
  ...Array.from({ length: MAX_SCORE - MIN_SCORE + 1 }, (_, index) => ({ value: String(MIN_SCORE + index), label: String(MIN_SCORE + index) })),
]

interface EvaluationFormProps {
  evaluation: Evaluation
  competencies: readonly EvaluatedCompetency[]
  onReload: () => void
  onSubmitted: (evaluation: Evaluation) => void
}

function EvaluationForm({ evaluation, competencies, onReload, onSubmitted }: EvaluationFormProps) {
  const form = useEvaluationForm(evaluation, competencies, onSubmitted)
  const { draft, errors } = form
  const names = new Map(competencies.map((competency) => [competency.competencyId, competency]))

  function setScore(competencyId: number, update: Partial<{ score: number | null; evidence: string }>) {
    form.change((current) => ({
      ...current,
      scores: current.scores.map((score) => (score.competencyId === competencyId ? { ...score, ...update } : score)),
    }))
  }

  return (
    <form
      className={evaluationStyles.form}
      aria-label="Evaluation form"
      noValidate
      onSubmit={(event) => {
        event.preventDefault()
        void form.save()
      }}
    >
      <p className={styles.muted}>
        {form.saved.version === 0 ? (
          'Draft, not saved yet.'
        ) : (
          <>
            Draft, last saved <DateTime value={form.saved.updatedAt} />.
          </>
        )}{' '}
        Only you can see it; HR sees your evaluation once you submit it.
      </p>
      <p>Score each competency from 1, the lowest, to 5, the highest; the rubrics of its questions describe each level.</p>
      {form.stale && <ConflictMessage onReload={onReload} />}
      {form.formError && (
        <p role="alert" className={styles.error}>
          {form.formError}
        </p>
      )}
      <fieldset disabled={form.busy !== null} className={evaluationStyles.fields}>
        {draft.scores.map((score) => {
          const competency = names.get(score.competencyId)
          return (
            <div key={score.competencyId} className={evaluationStyles.competency}>
              <h3>{competency?.name}</h3>
              {competency?.summary && <p className={styles.muted}>{competency.summary}</p>}
              <RadioGroupField
                label={`Score for ${competency?.name}`}
                name={`score-${score.competencyId}`}
                options={SCORE_OPTIONS}
                value={score.score === null ? '' : String(score.score)}
                onChange={(value) => setScore(score.competencyId, { score: value === '' ? null : Number(value) })}
                error={errors[`scores.${score.competencyId}.score`]}
              />
              <TextAreaField
                label={`Evidence for ${competency?.name}`}
                hint={`What the candidate said or did. Up to ${LIMITS.evidence} characters.`}
                value={score.evidence}
                maxLength={LIMITS.evidence}
                onChange={(event) => setScore(score.competencyId, { evidence: event.target.value })}
                error={errors[`scores.${score.competencyId}.evidence`]}
              />
            </div>
          )
        })}
        <SelectField
          label="Recommendation"
          hint="Needed to submit. It informs the hiring decision; people make it."
          value={draft.recommendation}
          onChange={(event) => form.change((current) => ({ ...current, recommendation: event.target.value as Recommendation | '' }))}
          error={errors.recommendation}
        >
          <option value="">No recommendation yet</option>
          {RECOMMENDATIONS.map((recommendation) => (
            <option key={recommendation} value={recommendation}>
              {RECOMMENDATION_LABELS[recommendation]}
            </option>
          ))}
        </SelectField>
        <TextAreaField
          label="General feedback"
          hint={`Needed to submit. Up to ${LIMITS.generalFeedback} characters.`}
          value={draft.generalFeedback}
          maxLength={LIMITS.generalFeedback}
          rows={6}
          onChange={(event) => form.change((current) => ({ ...current, generalFeedback: event.target.value }))}
          error={errors.generalFeedback}
        />
        <TextAreaField
          label="Strengths"
          hint={`Up to ${LIMITS.strengths} characters.`}
          value={draft.strengths}
          maxLength={LIMITS.strengths}
          onChange={(event) => form.change((current) => ({ ...current, strengths: event.target.value }))}
          error={errors.strengths}
        />
        <TextAreaField
          label="Weaknesses"
          hint={`Up to ${LIMITS.weaknesses} characters.`}
          value={draft.weaknesses}
          maxLength={LIMITS.weaknesses}
          onChange={(event) => form.change((current) => ({ ...current, weaknesses: event.target.value }))}
          error={errors.weaknesses}
        />
      </fieldset>
      {form.missing.length > 0 && (
        <div role="alert" className={styles.error}>
          <p>Before you can submit, your evaluation needs:</p>
          <ul>
            {form.missing.map((item) => (
              <li key={item}>{item}</li>
            ))}
          </ul>
        </div>
      )}
      <div className={styles.actions}>
        {/* Not disabled while busy, which would take the focus away; the form ignores the clicks */}
        <button type="submit" aria-disabled={form.busy !== null ? true : undefined}>
          {form.busy === 'saving' ? 'Saving…' : 'Save draft'}
        </button>
        <button type="button" onClick={form.requestSubmission} aria-disabled={form.busy !== null ? true : undefined}>
          Submit evaluation
        </button>
      </div>
      <LiveStatus message={form.notice} className={styles.notice} />
      <ConfirmDialog
        open={form.confirming}
        title="Submit your evaluation?"
        message={`A submitted evaluation is final: you cannot change it afterwards. HR will see it.${form.changed ? ' Your unsaved changes are saved first.' : ''}`}
        confirmLabel="Submit evaluation"
        cancelLabel="Keep editing"
        busy={form.busy === 'submitting'}
        onConfirm={() => void form.submit()}
        onCancel={form.cancelSubmission}
      />
    </form>
  )
}

function SubmittedEvaluation({ evaluation, competencies }: { evaluation: Evaluation; competencies: readonly EvaluatedCompetency[] }) {
  const scores = new Map(evaluation.scores.map((score) => [score.competencyId, score]))
  const texts: [string, string | null][] = [
    ['General feedback', evaluation.generalFeedback],
    ['Strengths', evaluation.strengths],
    ['Weaknesses', evaluation.weaknesses],
  ]
  return (
    <>
      <p>
        Submitted <DateTime value={evaluation.submittedAt ?? evaluation.updatedAt} />. A submitted evaluation is final and cannot be changed.
      </p>
      <table>
        <caption>Your scores</caption>
        <thead>
          <tr>
            <th scope="col">Competency</th>
            <th scope="col">Score</th>
            <th scope="col">Evidence</th>
          </tr>
        </thead>
        <tbody>
          {competencies.map((competency) => {
            const score = scores.get(competency.competencyId)
            return (
              <tr key={competency.competencyId}>
                <th scope="row">{competency.name}</th>
                <td>{score?.score ?? '–'}</td>
                <td className={styles.multiline}>{score?.evidence ?? <span className={styles.muted}>None</span>}</td>
              </tr>
            )
          })}
        </tbody>
      </table>
      <dl className={styles.details}>
        <dt>Recommendation</dt>
        <dd>{evaluation.recommendation ? RECOMMENDATION_LABELS[evaluation.recommendation] : '–'}</dd>
        {texts.map(([label, value]) => (
          <Fragment key={label}>
            <dt>{label}</dt>
            <dd className={styles.multiline}>{value ?? <span className={styles.muted}>None</span>}</dd>
          </Fragment>
        ))}
      </dl>
    </>
  )
}
