import { useEffect, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router'
import { errorMessage, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useHasRole } from '../../auth/useAuth'
import { changeSeniorityLevelStatus, getSeniorityLevel } from '../api'
import type { SeniorityLevel } from '../types'
import styles from './SeniorityLevelPages.module.css'

/** A message passed by the page that navigated here, such as "saved". */
function noticeFrom(state: unknown): string | null {
  return typeof state === 'object' && state !== null && 'notice' in state && typeof state.notice === 'string'
    ? state.notice
    : null
}

/** Every role can see a level; technical administrators can also edit it and change its status. */
export function SeniorityLevelDetailsPage() {
  const id = useParams().id ?? ''
  const location = useLocation()
  const navigate = useNavigate()
  const admin = useHasRole('TECHNICAL_ADMIN')
  const level = useAsync((signal) => getSeniorityLevel(id, signal), id)
  /** The level as returned by the last status change; newer than the loaded one until the next load. */
  const [changed, setChanged] = useState<SeniorityLevel | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [statusError, setStatusError] = useState<unknown>(null)
  const [notice, setNotice] = useState<string | null>(() => noticeFrom(location.state))

  // Shown once: without this, a browser reload or going back would show "saved" again
  useEffect(() => {
    if (noticeFrom(location.state)) {
      navigate(location.pathname, { replace: true, state: null })
    }
  }, [location.state, location.pathname, navigate])

  const data = changed?.id === id ? changed : level.data
  const loading = level.status === 'loading'

  async function changeStatus(active: boolean) {
    if (!data) {
      return
    }
    setBusy(true)
    setStatusError(null)
    setNotice(null)
    try {
      setChanged(await changeSeniorityLevelStatus(id, { active, version: data.version }))
      setNotice(active ? 'The seniority level has been activated.' : 'The seniority level has been deactivated.')
    } catch (error) {
      setStatusError(error)
    } finally {
      setBusy(false)
      setConfirming(false)
    }
  }

  function reload() {
    setStatusError(null)
    setNotice(null)
    setChanged(null)
    level.reload()
  }

  return (
    <>
      <p>
        <Link to="/seniority-levels">All seniority levels</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.name : 'Seniority level'}</h1>
      {/* Always present, so that screen readers announce the messages put into it */}
      <p role="status" className={styles.notice}>
        {notice}
      </p>
      {statusError !== null &&
        (isStaleVersion(statusError) ? (
          <ConflictMessage onReload={reload} />
        ) : (
          <p role="alert" className={styles.error}>
            {errorMessage(statusError)}
          </p>
        ))}
      {level.status === 'error' && <ErrorState error={level.error} onRetry={reload} />}
      {!data ? (
        level.status !== 'error' && <LoadingState label="Loading the seniority level" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={loading}>
            <dt>Code</dt>
            <dd>{data.code}</dd>
            <dt>Name</dt>
            <dd>{data.name}</dd>
            <dt>Description</dt>
            <dd className={styles.multiline}>{data.description ?? <span className={styles.muted}>No description</span>}</dd>
            <dt>Display order</dt>
            <dd>{data.displayOrder}</dd>
            <dt>Status</dt>
            <dd>{data.active ? 'Active' : 'Inactive'}</dd>
          </dl>
          {admin && (
            <div className={styles.actions}>
              <Link to="edit" className="secondary">
                Edit
              </Link>
              {data.active ? (
                <button type="button" className="secondary" onClick={() => setConfirming(true)} disabled={busy || loading}>
                  Deactivate
                </button>
              ) : (
                <button type="button" className="secondary" onClick={() => changeStatus(true)} disabled={busy || loading}>
                  Activate
                </button>
              )}
            </div>
          )}
          <ConfirmDialog
            open={confirming}
            title="Deactivate this seniority level?"
            message={`${data.name} can no longer be selected for new engineering roles. Roles that already use it keep it. You can activate it again later.`}
            confirmLabel="Deactivate"
            busy={busy}
            onConfirm={() => changeStatus(false)}
            onCancel={() => setConfirming(false)}
          />
        </>
      )}
    </>
  )
}
