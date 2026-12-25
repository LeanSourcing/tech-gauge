import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { PagedList } from '../../../shared/components/PagedList'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { isDay, startOfDay } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listInterviewerOptions, listInterviews } from '../api'
import interviewStyles from '../interview.module.css'
import {
  fullName,
  INTERVIEW_STATUS_LABELS,
  INTERVIEW_STATUS_TONES,
  INTERVIEW_STATUSES,
  type Interviewer,
  type InterviewQuery,
  type InterviewStatus,
} from '../types'

const FILTERS = {
  status: INTERVIEW_STATUSES,
  candidateId: isId,
  interviewerUserId: isId,
  from: isDay,
  to: isDay,
  direction: ['DESC'],
} as const

/**
 * HR only. Filters, order and page are kept in the address. The dates are whole days in the browser's time zone,
 * sent as instants; the end date is included. With a date, interviews without a time are left out, as the backend
 * does. The candidate filter comes from a candidate's page.
 */
export function InterviewListPage() {
  const list = useListParams(FILTERS)
  const interviewers = useAsync((signal) => listInterviewerOptions(signal), 'interviewer-options')
  const { status, candidateId, interviewerUserId, from, to, direction } = list.filters
  const invalidRange = from !== null && to !== null && to < from
  // The order is not a filter: it does not change which interviews match
  const filtered = Object.entries(list.filters).some(([name, value]) => name !== 'direction' && value !== null)
  const clearCandidate = () => list.filter('candidateId', '')
  const query: InterviewQuery = {
    status: (status as InterviewStatus | null) ?? undefined,
    candidateId: candidateId ? Number(candidateId) : undefined,
    interviewerUserId: interviewerUserId ? Number(interviewerUserId) : undefined,
    from: from ? startOfDay(from) : undefined,
    to: to ? startOfDay(to, 1) : undefined,
    direction: direction === 'DESC' ? 'DESC' : undefined,
    page: list.page,
  }

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Interviews</h1>
      </div>
      <form role="search" aria-label="Interviews" className={styles.filters} onSubmit={(event) => event.preventDefault()}>
        <div className={styles.filter}>
          <label htmlFor="interview-status">Status</label>
          <select id="interview-status" value={status ?? ''} onChange={(event) => list.filter('status', event.target.value)}>
            <option value="">All</option>
            {INTERVIEW_STATUSES.map((value) => (
              <option key={value} value={value}>
                {INTERVIEW_STATUS_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="interview-interviewer">Interviewer</label>
          <select
            id="interview-interviewer"
            value={interviewerUserId ?? ''}
            onChange={(event) => list.filter('interviewerUserId', event.target.value)}
          >
            <option value="">All interviewers</option>
            {/* Only available interviewers are options; another one from the address still shows as selected */}
            {interviewerUserId && !interviewers.data?.some((item) => String(item.id) === interviewerUserId) && (
              <option value={interviewerUserId}>{interviewers.data ? 'Other interviewer' : 'Loading…'}</option>
            )}
            {interviewers.data?.map((item) => (
              <option key={item.id} value={item.id}>
                {fullName(item)}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="interview-from">From</label>
          <input id="interview-from" type="date" value={from ?? ''} onChange={(event) => list.filter('from', event.target.value)} />
        </div>
        <div className={styles.filter}>
          <label htmlFor="interview-to">To</label>
          <input id="interview-to" type="date" value={to ?? ''} onChange={(event) => list.filter('to', event.target.value)} />
        </div>
        <div className={styles.filter}>
          <label htmlFor="interview-order">Order</label>
          <select id="interview-order" value={direction ?? ''} onChange={(event) => list.filter('direction', event.target.value)}>
            <option value="">Soonest first</option>
            <option value="DESC">Latest first</option>
          </select>
        </div>
      </form>
      {invalidRange ? (
        <>
          {candidateId && <CandidateFilter onClear={clearCandidate} />}
          <p role="alert" className={styles.error}>
            The end date is before the start date.
          </p>
        </>
      ) : (
        <InterviewResults query={query} filtered={filtered} onPage={list.goToPage} onClearCandidate={clearCandidate} />
      )}
    </>
  )
}

/** The candidate's name is not in the address: it comes from the results, when there are any. */
function CandidateFilter({ name, onClear }: { name?: string; onClear: () => void }) {
  return (
    <p className={interviewStyles.candidateFilter}>
      {name ? `Showing the interviews of ${name}.` : 'Showing the interviews of one candidate.'}{' '}
      <button type="button" className="secondary" onClick={onClear}>
        Show every candidate
      </button>
    </p>
  )
}

interface InterviewResultsProps {
  query: InterviewQuery
  filtered: boolean
  onPage: (page: number) => void
  onClearCandidate: () => void
}

function InterviewResults({ query, filtered, onPage, onClearCandidate }: InterviewResultsProps) {
  const interviews = useAsync((signal) => listInterviews(query, signal), JSON.stringify(query))
  const candidateName = interviews.data?.content.find((interview) => interview.candidate.id === query.candidateId)?.candidate.fullName
  return (
    <>
      {query.candidateId !== undefined && <CandidateFilter name={candidateName} onClear={onClearCandidate} />}
      <PagedList
        result={interviews}
        label="interviews"
        filtered={filtered}
        emptyMessage="There are no interviews yet."
        noMatchMessage="No interviews match the filters."
        onPage={onPage}
      >
        {(page) => (
          <table aria-busy={interviews.status === 'loading'}>
            <caption className="visually-hidden">Interviews, {page.totalElements} in total</caption>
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
                    {interview.scheduledAt ? <DateTime value={interview.scheduledAt} /> : <span className={styles.muted}>Not planned yet</span>}
                    <br />
                    <span className={styles.muted}>{interview.durationMinutes} minutes</span>
                  </td>
                  <th scope="row">
                    <Link to={`/interviews/${interview.id}`}>
                      {interview.candidate.fullName}
                      <span className="visually-hidden">, {interview.templateName}</span>
                    </Link>
                  </th>
                  <td>
                    {interview.engineeringRole.name}
                    {!interview.engineeringRole.active && <span className={styles.muted}> (inactive)</span>}
                  </td>
                  <td>{interview.templateName}</td>
                  <td>
                    <InterviewerNames interviewers={interview.interviewers} />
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

function InterviewerNames({ interviewers }: { interviewers: Interviewer[] }) {
  if (interviewers.length === 0) {
    return <span className={styles.muted}>None yet</span>
  }
  return (
    <ul className={interviewStyles.names}>
      {interviewers.map((interviewer) => (
        <li key={interviewer.id}>
          {fullName(interviewer)}
          {!interviewer.available && <span className={styles.muted}> (no longer available)</span>}
        </li>
      ))}
    </ul>
  )
}
