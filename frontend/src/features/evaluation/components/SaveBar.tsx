import { Link } from 'react-router'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { competencyOfField } from '../types'
import { useEvaluation } from './useEvaluation'

/**
 * The bar that stays at the bottom of every step while the evaluation is a draft (W4): whether there are unsaved
 * changes, the result of the last save (announced), its errors with links to the steps whose fields they mark, and
 * "Save draft" for saving within a step. Submitting is in the summary.
 */
export function SaveBar() {
  const { state, competencies, stepHref } = useEvaluation()
  if (state.kind !== 'draft') {
    return null
  }
  const { form } = state
  const fields = Object.keys(form.errors)
  const steps = [
    ...competencies.filter((competency) => fields.some((field) => competencyOfField(field) === competency.competencyId)),
    ...(fields.some((field) => competencyOfField(field) === null) ? [{ competencyId: null, name: 'Summary' }] : []),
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
              {steps.map((step, index) => (
                <span key={step.competencyId ?? 'summary'}>
                  {index > 0 && ', '}
                  <Link to={stepHref(step.competencyId ?? 'summary')}>{step.name}</Link>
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
