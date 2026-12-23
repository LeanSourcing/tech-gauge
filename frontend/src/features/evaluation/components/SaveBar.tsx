import { Link } from 'react-router'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { competencyOfField, questionOfField, type EvaluatedCompetency, type EvaluatedQuestion } from '../types'
import { useEvaluation } from './useEvaluation'

type Step = number | 'others' | 'summary'

/** The step that shows a form field: its competency's, the other questions' (EVA-10) or the summary. */
function stepOfField(field: string, competencies: readonly EvaluatedCompetency[], questions: readonly EvaluatedQuestion[]): Step {
  const competency = competencyOfField(field)
  if (competency !== null) {
    return competency
  }
  const questionId = questionOfField(field)
  if (questionId === null) {
    return 'summary'
  }
  const question = questions.find((item) => item.questionId === questionId)
  return question && competencies.some((item) => item.competencyId === question.competencyId) ? question.competencyId : 'others'
}

/**
 * The bar that stays at the bottom of every step while the evaluation is a draft (W4): whether there are unsaved
 * changes, the result of the last save (announced), its errors with links to the steps whose fields they mark, and
 * "Save draft" for saving within a step. Submitting is in the summary.
 */
export function SaveBar() {
  const { state, competencies, questions, stepHref } = useEvaluation()
  if (state.kind !== 'draft') {
    return null
  }
  const { form } = state
  const marked = new Set(Object.keys(form.errors).map((field) => stepOfField(field, competencies, questions)))
  // In the order of the steps
  const steps: { step: Step; name: string }[] = [
    ...competencies.filter(({ competencyId }) => marked.has(competencyId)).map(({ competencyId, name }) => ({ step: competencyId, name })),
    ...(marked.has('others') ? [{ step: 'others' as const, name: 'Other questions' }] : []),
    ...(marked.has('summary') ? [{ step: 'summary' as const, name: 'Summary' }] : []),
  ]
  return (
    <div className={evaluationStyles.saveBar} role="region" aria-label="Saving your evaluation">
      {form.stale && <ConflictMessage onReload={state.reload} />}
      {form.formError && (
        <div role="alert" className={styles.error}>
          <p>{form.formError}</p>
          {steps.length > 0 && (
            <p>
              Marked fields are in:{' '}
              {steps.map(({ step, name }, index) => (
                <span key={step}>
                  {index > 0 && ', '}
                  <Link to={stepHref(step)}>{name}</Link>
                </span>
              ))}
            </p>
          )}
        </div>
      )}
      <div className={evaluationStyles.saveRow}>
        <LiveStatus message={form.saving ? 'Saving…' : form.notice} className={styles.notice} />
        {!form.saving && form.changed && <span className={styles.muted}>Unsaved changes</span>}
        {/* Not disabled while a save runs, which would take the focus away; the form waits for it */}
        <button type="button" onClick={() => void form.save()} aria-disabled={form.submitting ? true : undefined}>
          Save draft
        </button>
      </div>
    </div>
  )
}
