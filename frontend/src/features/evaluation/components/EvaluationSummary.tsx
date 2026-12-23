import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { DateTime } from '../../../shared/components/DateTime'
import { SelectField, TextAreaField } from '../../../shared/components/FormField'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import styles from '../../../shared/styles/pages.module.css'
import { LIMITS, RECOMMENDATION_LABELS, RECOMMENDATIONS, scoreLabel, type Recommendation, type Score } from '../types'
import { EvaluationContent } from './EvaluationContent'
import { QuestionNotes } from './QuestionNotes'
import { useEvaluation } from './useEvaluation'

/**
 * The last step of the workspace (W5): the competency scores at a glance with links to their steps, the
 * recommendation and the texts, what is still missing, and the submission; once submitted, the whole evaluation,
 * read-only.
 */
export function EvaluationSummary() {
  const { state, competencies, questions, stepHref } = useEvaluation()
  if (state.kind === 'waiting' || state.kind === 'notStarted' || state.kind === 'loading' || state.kind === 'error') {
    return (
      <p className={styles.muted}>
        {state.kind === 'waiting' ? 'You can evaluate once HR starts the interview.' : 'Your evaluation has not started.'}{' '}
        <Link to={stepHref('overview')}>Go to the overview</Link>
      </p>
    )
  }
  if (state.kind === 'submitted') {
    const { evaluation } = state
    return (
      <>
        <LiveStatus message={state.notice} className={styles.notice} />
        <p>
          Submitted <DateTime value={evaluation.submittedAt ?? evaluation.updatedAt} />. A submitted evaluation is final and cannot be
          changed.
        </p>
        <EvaluationContent
          competencies={competencies}
          scores={evaluation.scores}
          caption="Your scores"
          recommendation={evaluation.recommendation}
          generalFeedback={evaluation.generalFeedback}
          strengths={evaluation.strengths}
          weaknesses={evaluation.weaknesses}
        />
        <QuestionNotes questions={questions} marks={evaluation.questions} caption="Your question notes (not part of the scoring)" />
      </>
    )
  }
  const { form } = state
  const { draft, errors } = form
  return (
    <>
      <table>
        <caption>Your scores</caption>
        <thead>
          <tr>
            <th scope="col">Competency</th>
            <th scope="col">Score</th>
          </tr>
        </thead>
        <tbody>
          {competencies.map((competency) => {
            const score = draft.scores.find((item) => item.competencyId === competency.competencyId)?.score ?? null
            return (
              <tr key={competency.competencyId}>
                <th scope="row">
                  <Link to={stepHref(competency.competencyId)}>{competency.name}</Link>
                </th>
                <td>{score !== null ? scoreLabel(score as Score) : <span className={styles.muted}>No score yet</span>}</td>
              </tr>
            )
          })}
        </tbody>
      </table>
      <form
        aria-label="Evaluation form"
        noValidate
        onSubmit={(event) => {
          event.preventDefault()
          form.requestSubmission()
        }}
      >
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
        {form.missing.length > 0 && (
          <div role="alert" className={styles.error}>
            <p>Before you can submit, your evaluation needs:</p>
            <ul>
              {form.missing.map((item) => (
                <li key={item.label}>
                  {item.competencyId !== null ? <Link to={stepHref(item.competencyId)}>{item.label}</Link> : item.label}
                </li>
              ))}
            </ul>
          </div>
        )}
        <p>
          <button type="submit" aria-disabled={form.submitting ? true : undefined}>
            Submit evaluation
          </button>
        </p>
      </form>
      <ConfirmDialog
        open={form.confirming}
        title="Submit your evaluation?"
        message={`A submitted evaluation is final: you cannot change it afterwards. HR will see it.${form.changed ? ' Your unsaved changes are saved first.' : ''}`}
        confirmLabel="Submit evaluation"
        cancelLabel="Keep editing"
        busy={form.submitting}
        onConfirm={() => void form.submit()}
        onCancel={form.cancelSubmission}
      />
    </>
  )
}
