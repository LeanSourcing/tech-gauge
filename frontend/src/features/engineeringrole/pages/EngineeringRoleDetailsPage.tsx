import { useId } from 'react'
import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { ActiveBadge } from '../../../shared/components/StatusBadge'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { useHasRole } from '../../auth/useAuth'
import { changeEngineeringRoleStatus, getEngineeringRole } from '../api'
import { REQUIRED_TOTAL_WEIGHT } from '../types'

const INACTIVE = (
  <>
    {' '}
    <span className={styles.muted}>(inactive)</span>
  </>
)

/**
 * Every role can see a role and its competencies. Technical administrators can also edit it, edit its competencies
 * and change its status; activation needs competency weights totalling 100.
 */
export function EngineeringRoleDetailsPage() {
  const id = useIdParam()
  const admin = useHasRole('TECHNICAL_ADMIN')
  const reasonId = useId()
  const loaded = useAsync((signal) => getEngineeringRole(id, signal), id)
  const status = useStatusChange(id, loaded, (active: boolean, version) => changeEngineeringRoleStatus(id, { active, version }),
    (active) => (active ? 'The engineering role has been activated.' : 'The engineering role has been deactivated.'),
  )
  const { data } = status
  const canActivate = data?.totalWeight === REQUIRED_TOTAL_WEIGHT

  return (
    <>
      <p>
        <Link to="/engineering-roles">All engineering roles</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.name : 'Engineering role'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the engineering role" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Name</dt>
            <dd>{data.name}</dd>
            <dt>Seniority level</dt>
            <dd>
              {data.seniorityLevel.name}
              {!data.seniorityLevel.active && INACTIVE}
            </dd>
            <dt>Default interview duration</dt>
            <dd>{data.defaultDurationMinutes} minutes</dd>
            <dt>Description</dt>
            <dd className={styles.multiline}>{data.description ?? <span className={styles.muted}>No description</span>}</dd>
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
              <Link to="competencies" className="secondary">
                Edit competencies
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
                  disabled={status.busy || status.loading || !canActivate}
                  aria-describedby={canActivate ? undefined : reasonId}
                >
                  Activate
                </button>
              )}
            </div>
          )}
          {admin && !data.active && !canActivate && (
            <p id={reasonId} className={styles.muted}>
              The role can be activated when its competency weights total {REQUIRED_TOTAL_WEIGHT}; they total{' '}
              {data.totalWeight}.
            </p>
          )}
          <h2>Competencies</h2>
          <p>
            Total weight: {data.totalWeight} of {REQUIRED_TOTAL_WEIGHT}
          </p>
          {data.competencies.length === 0 ? (
            <p className={styles.muted}>No competencies yet.</p>
          ) : (
            <table>
              <caption className="visually-hidden">Competencies of {data.name}, in display order</caption>
              <thead>
                <tr>
                  <th scope="col">Competency</th>
                  <th scope="col">Category</th>
                  <th scope="col">Weight</th>
                  <th scope="col">Mandatory</th>
                  <th scope="col">Minimum score</th>
                  <th scope="col">Expected score</th>
                </tr>
              </thead>
              <tbody>
                {data.competencies.map((item) => (
                  <tr key={item.competency.id}>
                    <th scope="row">
                      {item.competency.name}
                      {!item.competency.active && INACTIVE}
                    </th>
                    <td>{CATEGORY_LABELS[item.competency.category]}</td>
                    <td>{item.weight}%</td>
                    <td>{item.mandatory ? 'Yes' : 'No'}</td>
                    <td>{item.minimumScore ?? '–'}</td>
                    <td>{item.expectedScore ?? '–'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <ConfirmDialog
            open={status.confirming}
            title="Deactivate this engineering role?"
            message={`${data.name} can no longer be used for new interview templates. You can activate it again later.`}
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
