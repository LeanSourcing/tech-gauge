import { useId, useState } from 'react'
import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { formatDate } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { changeApplicationStatus, getCandidate } from '../api'
import candidateStyles from '../candidate.module.css'
import {
  APPLICATION_STATUS_CHANGES,
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUS_TONES,
  INACTIVE_SUFFIX,
  isFinal,
  isOpen,
  isWebAddress,
  type ApplicationStatus,
  type CandidateApplication,
} from '../types'

/** A status change of one application; the role names it in messages, which never carry personal data. */
interface StatusTarget {
  applicationId: number
  roleName: string
  status: ApplicationStatus
}

function statusNotice(target: StatusTarget): string {
  return `The application for ${target.roleName} is now ${APPLICATION_STATUS_LABELS[target.status].toLowerCase()}.`
}

function NotGiven() {
  return <span className={styles.muted}>Not given</span>
}

/** A web address opens in a new tab, without access to this page; anything else is shown as text. */
function ProfileReference({ value }: { value: string }) {
  return isWebAddress(value) ? (
    <a href={value.trim()} target="_blank" rel="noopener noreferrer">
      {value} <span className="visually-hidden">(opens in a new tab)</span>
    </a>
  ) : (
    <>{value}</>
  )
}

interface StatusControlProps {
  application: CandidateApplication
  disabled: boolean
  onChange: (status: ApplicationStatus) => void
}

/** The allowed next statuses of an open application, chosen and then applied. */
function StatusControl({ application, disabled, onChange }: StatusControlProps) {
  const selectId = useId()
  const options = APPLICATION_STATUS_CHANGES[application.status]
  const [target, setTarget] = useState<ApplicationStatus>(options[0])
  return (
    <div className={candidateStyles.statusControl}>
      <label htmlFor={selectId} className="visually-hidden">
        New status for {application.engineeringRole.name}
      </label>
      <select id={selectId} value={target} onChange={(event) => setTarget(event.target.value as ApplicationStatus)} disabled={disabled}>
        {options.map((option) => (
          <option key={option} value={option}>
            {APPLICATION_STATUS_LABELS[option]}
          </option>
        ))}
      </select>
      <button type="button" className="secondary" onClick={() => onChange(target)} disabled={disabled}>
        Change status <span className="visually-hidden">of {application.engineeringRole.name}</span>
      </button>
    </div>
  )
}

/**
 * HR only: the candidate with the internal notes and the applications, newest first. Open applications can be edited
 * and change status; a final status (hired, rejected, withdrawn) is confirmed first, as it cannot be undone.
 */
export function CandidateDetailsPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getCandidate(id, signal), id)
  const status = useStatusChange(
    id,
    loaded,
    (target: StatusTarget, version) => changeApplicationStatus(id, target.applicationId, { status: target.status, version }),
    statusNotice,
  )
  const [pending, setPending] = useState<StatusTarget | null>(null)
  const { data } = status

  function requestChange(application: CandidateApplication, target: ApplicationStatus) {
    const change = { applicationId: application.id, roleName: application.engineeringRole.name, status: target }
    if (isFinal(target)) {
      setPending(change)
    } else {
      void status.changeStatus(change)
    }
  }

  return (
    <>
      <p>
        <Link to="/candidates">All candidates</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.fullName : 'Candidate'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data ? (
        status.loadError === null && <LoadingState label="Loading the candidate" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Email</dt>
            <dd>{data.email}</dd>
            <dt>Phone</dt>
            <dd>{data.phone ?? <NotGiven />}</dd>
            <dt>Profile reference</dt>
            <dd>{data.profileReference ? <ProfileReference value={data.profileReference} /> : <NotGiven />}</dd>
            <dt>Internal notes</dt>
            <dd className={styles.multiline}>{data.internalNotes ?? <span className={styles.muted}>No notes</span>}</dd>
            <dt>Created</dt>
            <dd>
              <DateTime value={data.createdAt} />
            </dd>
            <dt>Last changed</dt>
            <dd>
              <DateTime value={data.updatedAt} />
            </dd>
          </dl>
          <div className={styles.actions}>
            <Link to="edit" className="secondary">
              Edit details
            </Link>
          </div>
          <div className={styles.heading}>
            <h2>Applications</h2>
            <div className={candidateStyles.rowActions}>
              {/* The interview list, filtered to the candidate; the address names only the ID */}
              <Link to={`/interviews?candidateId=${data.id}`}>View interviews</Link>
              <Link to="applications/new" className="secondary">
                Add application
              </Link>
            </div>
          </div>
          {data.applications.length === 0 ? (
            <p>{data.fullName} has not applied for a role yet.</p>
          ) : (
            <table aria-busy={status.busy}>
              <caption className="visually-hidden">Applications of {data.fullName}, newest first</caption>
              <thead>
                <tr>
                  <th scope="col">Engineering role</th>
                  <th scope="col">Recruitment reference</th>
                  <th scope="col">Applied on</th>
                  <th scope="col">Status</th>
                  <th scope="col">Last changed</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {data.applications.map((application) => (
                  <tr key={application.id}>
                    <th scope="row">
                      {application.engineeringRole.name}
                      {!application.engineeringRole.active && <span className={styles.muted}>{INACTIVE_SUFFIX}</span>}
                    </th>
                    <td>{application.recruitmentReference ?? '–'}</td>
                    <td>
                      <time dateTime={application.appliedOn}>{formatDate(application.appliedOn)}</time>
                    </td>
                    <td>
                      <StatusBadge tone={APPLICATION_STATUS_TONES[application.status]}>
                        {APPLICATION_STATUS_LABELS[application.status]}
                      </StatusBadge>
                    </td>
                    <td>
                      <DateTime value={application.updatedAt} />
                    </td>
                    <td>
                      {isOpen(application.status) ? (
                        <div className={candidateStyles.rowActions}>
                          <Link to={`applications/${application.id}/edit`}>
                            Edit <span className="visually-hidden">the application for {application.engineeringRole.name}</span>
                          </Link>
                          {/* Interviews are only for applications that are new or in process, as in the interview feature's
                              SCHEDULABLE_APPLICATION_STATUSES; the page is in the interview feature */}
                          {(application.status === 'NEW' || application.status === 'IN_PROCESS') && (
                            <Link to={`applications/${application.id}/interviews/new`}>
                              Schedule interview <span className="visually-hidden">for {application.engineeringRole.name}</span>
                            </Link>
                          )}
                          {/* Keyed by status, so the choice starts again from the allowed changes of the new status */}
                          <StatusControl
                            key={application.status}
                            application={application}
                            disabled={status.busy || status.loading}
                            onChange={(target) => requestChange(application, target)}
                          />
                        </div>
                      ) : (
                        <span className={styles.muted}>Closed</span>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
          <ConfirmDialog
            open={pending !== null}
            title={pending ? `Mark the application as ${APPLICATION_STATUS_LABELS[pending.status].toLowerCase()}?` : ''}
            message={
              pending
                ? `The application for ${pending.roleName} will be closed and cannot be reopened or changed. A new attempt is a new application.`
                : ''
            }
            confirmLabel={pending ? `Mark as ${APPLICATION_STATUS_LABELS[pending.status].toLowerCase()}` : 'Confirm'}
            busy={status.busy}
            onConfirm={() => {
              if (pending) {
                void status.changeStatus(pending).finally(() => setPending(null))
              }
            }}
            onCancel={() => setPending(null)}
          />
        </>
      )}
    </>
  )
}
