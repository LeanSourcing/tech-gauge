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
import { useHasRole } from '../../auth/useAuth'
import { changeSeniorityLevelStatus, getSeniorityLevel } from '../api'

/** Every role can see a level; technical administrators can also edit it and change its status. */
export function SeniorityLevelDetailsPage() {
  const id = useIdParam()
  const admin = useHasRole('TECHNICAL_ADMIN')
  const loaded = useAsync((signal) => getSeniorityLevel(id, signal), id)
  const status = useStatusChange(id, loaded, (active: boolean, version) => changeSeniorityLevelStatus(id, { active, version }),
    (active) => (active ? 'The seniority level has been activated.' : 'The seniority level has been deactivated.'),
  )
  const { data } = status

  return (
    <>
      <p>
        <Link to="/seniority-levels">All seniority levels</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.name : 'Seniority level'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the seniority level" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Code</dt>
            <dd>{data.code}</dd>
            <dt>Name</dt>
            <dd>{data.name}</dd>
            <dt>Description</dt>
            <dd className={styles.multiline}>{data.description ?? <span className={styles.muted}>No description</span>}</dd>
            <dt>Display order</dt>
            <dd>{data.displayOrder}</dd>
            <dt>Status</dt>
            <dd>
              <ActiveBadge active={data.active} />
            </dd>
          </dl>
          {admin && (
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
          )}
          <ConfirmDialog
            open={status.confirming}
            title="Deactivate this seniority level?"
            message={`${data.name} can no longer be selected for new engineering roles. Roles that already use it keep it. You can activate it again later.`}
            confirmLabel="Deactivate"
            busy={status.busy}
            onConfirm={() => status.changeStatus(false)}
            onCancel={() => status.setConfirming(false)}
          />
        </>
      )}
    </>
  )
}
