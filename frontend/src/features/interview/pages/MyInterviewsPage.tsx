import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { PagedList } from '../../../shared/components/PagedList'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listAssignedInterviews } from '../api'
import interviewStyles from '../interview.module.css'
import {
  ASSIGNED_STATUSES,
  fullName,
  INTERVIEW_STATUS_LABELS,
  INTERVIEW_STATUS_TONES,
  type AssignedInterviewQuery,
  type AssignedStatus,
} from '../types'

const FILTERS = { status: ASSIGNED_STATUSES, direction: ['DESC'] } as const

/**
 * Interviewers only: the interviews they are assigned to, once scheduled (I12). Each opens its workspace. The
 * status filter, the order and the page are kept in the address.
 */
export function MyInterviewsPage() {
  const list = useListParams(FILTERS)
  const { status, direction } = list.filters
  const query: AssignedInterviewQuery = {
    status: (status as AssignedStatus | null) ?? undefined,
    direction: direction === 'DESC' ? 'DESC' : undefined,
    page: list.page,
  }
  const interviews = useAsync((signal) => listAssignedInterviews(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>My interviews</h1>
      </div>
      <form role="search" aria-label="My interviews" className={styles.filters} onSubmit={(event) => event.preventDefault()}>
        <div className={styles.filter}>
          <label htmlFor="my-interview-status">Status</label>
          <select id="my-interview-status" value={status ?? ''} onChange={(event) => list.filter('status', event.target.value)}>
            <option value="">All</option>
            {ASSIGNED_STATUSES.map((value) => (
              <option key={value} value={value}>
                {INTERVIEW_STATUS_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="my-interview-order">Order</label>
          <select id="my-interview-order" value={direction ?? ''} onChange={(event) => list.filter('direction', event.target.value)}>
            <option value="">Soonest first</option>
            <option value="DESC">Latest first</option>
          </select>
        </div>
      </form>
      <PagedList
        result={interviews}
        label="your interviews"
        filtered={status !== null}
        emptyMessage="You have no interviews yet. They appear here once HR schedules an interview with you."
        noMatchMessage="None of your interviews has this status."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={interviews.status === 'loading'}>
            <caption className="visually-hidden">Your interviews, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Time</th>
                <th scope="col">Candidate</th>
                <th scope="col">Engineering role</th>
                <th scope="col">Template</th>
                <th scope="col">Interviewers</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((interview) => (
                <tr key={interview.id}>
                  <td>
                    <DateTime value={interview.scheduledAt} />
                    <br />
                    <span className={styles.muted}>{interview.durationMinutes} minutes</span>
                  </td>
                  <th scope="row">
                    <Link to={`/my-interviews/${interview.id}`}>
                      {interview.candidate.fullName}
                      <span className="visually-hidden">, {interview.templateName}</span>
                    </Link>
                  </th>
                  <td>{interview.engineeringRole.name}</td>
                  <td>{interview.templateName}</td>
                  <td>
                    <ul className={interviewStyles.names}>
                      {interview.interviewers.map((interviewer) => (
                        <li key={interviewer.id}>{fullName(interviewer)}</li>
                      ))}
                    </ul>
                  </td>
                  <td>
                    <StatusBadge tone={INTERVIEW_STATUS_TONES[interview.status]}>{INTERVIEW_STATUS_LABELS[interview.status]}</StatusBadge>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}
