import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import { LoadingState } from '../../../shared/components/LoadingState'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { useEvaluation } from './useEvaluation'

/** The evaluation's status on the workspace's overview, with the button that starts it (W6). */
export function EvaluationStatus() {
  const { state, stepHref } = useEvaluation()
  return (
    <section aria-labelledby="your-evaluation" className={evaluationStyles.status}>
      <h3 id="your-evaluation">Your evaluation</h3>
      {state.kind === 'waiting' && <p className={styles.muted}>You can evaluate once HR starts the interview.</p>}
      {state.kind === 'loading' && <LoadingState label="Loading your evaluation" />}
      {state.kind === 'error' && <ErrorState error={state.error} onRetry={state.retry} />}
      {state.kind === 'notStarted' && (
        <>
          <p>
            Not started. Start your evaluation to score each competency in its step and record your feedback in the summary. You
            can save a draft and submit it later.
          </p>
          {state.startError && (
            <p role="alert" className={styles.error}>
              {state.startError}
            </p>
          )}
          <p>
            <button type="button" onClick={state.start} disabled={state.starting}>
              {state.starting ? 'Starting…' : 'Start evaluation'}
            </button>
          </p>
        </>
      )}
      {state.kind === 'draft' && (
        <>
          <LiveStatus message={state.started ? 'Your evaluation has started.' : null} className={styles.notice} />
          <p>
            {state.form.saved.version === 0 ? (
              'Draft, not saved yet.'
            ) : (
              <>
                Draft, last saved <DateTime value={state.form.saved.updatedAt} />.
              </>
            )}{' '}
            Only you can see it; HR sees your evaluation once you submit it. Your draft is saved whenever you move to another step.
          </p>
        </>
      )}
      {state.kind === 'submitted' && (
        <p>
          Submitted <DateTime value={state.evaluation.submittedAt ?? state.evaluation.updatedAt} />. A submitted evaluation is final and
          cannot be changed. <Link to={stepHref('summary')}>See it in the summary</Link>.
        </p>
      )}
    </section>
  )
}
