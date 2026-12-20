import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { ActiveBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { changeCompetencyStatus, getCompetency } from '../api'
import { CATEGORY_LABELS } from '../types'

interface CompetencyDetailsPageProps {
  /**
   * Content from other features shown under the details, such as the competency's questions. The app's routes
   * provide it, so that this feature does not depend on the others.
   */
  renderRelated?: (competencyId: number) => ReactNode
}

/** Technical administrators only, because the details contain the evaluation criteria. */
export function CompetencyDetailsPage({ renderRelated }: CompetencyDetailsPageProps) {
  const id = useIdParam()
  const loaded = useAsync((signal) => getCompetency(id, signal), id)
  const status = useStatusChange(id, loaded, (active: boolean, version) => changeCompetencyStatus(id, { active, version }),
    (active) => (active ? 'The competency has been activated.' : 'The competency has been deactivated.'),
  )
  const { data } = status

  return (
    <>
      <p>
        <Link to="/competencies">All competencies</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.name : 'Competency'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the competency" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Name</dt>
            <dd>{data.name}</dd>
            <dt>Category</dt>
            <dd>{CATEGORY_LABELS[data.category]}</dd>
            <dt>Description</dt>
            <dd className={styles.multiline}>{data.description ?? <span className={styles.muted}>No description</span>}</dd>
            <dt>Evaluation criteria</dt>
            <dd className={styles.multiline}>{data.evaluationCriteria}</dd>
            <dt>Status</dt>
            <dd>
              <ActiveBadge active={data.active} />
            </dd>
          </dl>
          <div className={styles.actions}>
            <Link to="edit" className="secondary">
              Edit
            </Link>
            {data.active ? (
              <button
                type="button"
                className="secondary"
                onClick={() => status.setConfirming(true)}
                disabled={status.busy || status.loading}
              >
                Deactivate
              </button>
            ) : (
              <button
                type="button"
                className="secondary"
                onClick={() => status.changeStatus(true)}
                disabled={status.busy || status.loading}
              >
                Activate
              </button>
            )}
          </div>
          <ConfirmDialog
            open={status.confirming}
            title="Deactivate this competency?"
            message={`${data.name} can no longer be selected for engineering roles. Roles that already use it keep it. Its name can then be used by another competency. You can activate it again later.`}
            confirmLabel="Deactivate"
            busy={status.busy}
            onConfirm={() => status.changeStatus(false)}
            onCancel={() => status.setConfirming(false)}
          />
          {renderRelated?.(data.id)}
        </>
      )}
    </>
  )
}
