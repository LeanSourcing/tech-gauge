import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { formatDate } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useNavigationNotice } from '../../../shared/hooks/useNavigationNotice'
import styles from '../../../shared/styles/pages.module.css'
import { getCandidate } from '../api'
import { APPLICATION_STATUS_LABELS, APPLICATION_STATUS_TONES, INACTIVE_SUFFIX, isWebAddress } from '../types'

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

/** HR only: the candidate with the internal notes and the applications, newest first. */
export function CandidateDetailsPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getCandidate(id, signal), id)
  const [notice] = useNavigationNotice()
  const data = loaded.data

  return (
    <>
      <p>
        <Link to="/candidates">All candidates</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.fullName : 'Candidate'}</h1>
      <p role="status" className={styles.notice}>
        {notice}
      </p>
      {loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />}
      {!data ? (
        loaded.status !== 'error' && <LoadingState label="Loading the candidate" />
      ) : (
        <>
          <dl className={styles.details}>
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
          <h2>Applications</h2>
          {data.applications.length === 0 ? (
            <p>{data.fullName} has not applied for a role yet.</p>
          ) : (
            <table>
              <caption className="visually-hidden">Applications of {data.fullName}, newest first</caption>
              <thead>
                <tr>
                  <th scope="col">Engineering role</th>
                  <th scope="col">Recruitment reference</th>
                  <th scope="col">Applied on</th>
                  <th scope="col">Status</th>
                  <th scope="col">Last changed</th>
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
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </>
      )}
    </>
  )
}
