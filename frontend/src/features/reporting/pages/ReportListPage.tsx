import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { PagedList } from '../../../shared/components/PagedList'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listReports } from '../api'
import { HIRING_DECISION_LABELS, submittedText, type ReportQuery } from '../types'

const FILTERS = { direction: ['ASC'] } as const

/**
 * Hiring managers only: the reports of the completed interviews HR assigned them to (RPT-04, R6), newest first. The
 * order and the page are kept in the address.
 */
export function ReportListPage() {
  const list = useListParams(FILTERS)
  const { direction } = list.filters
  const query: ReportQuery = { direction: direction === 'ASC' ? 'ASC' : undefined, page: list.page }
  const reports = useAsync((signal) => listReports(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Reports</h1>
      </div>
      <form role="search" aria-label="Reports" className={styles.filters} onSubmit={(event) => event.preventDefault()}>
        <div className={styles.filter}>
          <label htmlFor="report-order">Order</label>
          <select id="report-order" value={direction ?? ''} onChange={(event) => list.filter('direction', event.target.value)}>
            <option value="">Newest first</option>
            <option value="ASC">Oldest first</option>
          </select>
        </div>
      </form>
      <PagedList
        result={reports}
        label="your reports"
        filtered={false}
        emptyMessage="No reports yet. They appear here once HR assigns you to an interview and it is completed."
        noMatchMessage="No reports yet."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={reports.status === 'loading'}>
            <caption className="visually-hidden">Your reports, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Time</th>
                <th scope="col">Candidate</th>
                <th scope="col">Engineering role</th>
                <th scope="col">Template</th>
                <th scope="col">Evaluations</th>
                <th scope="col">Decision</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((report) => (
                <tr key={report.interviewId}>
                  <td>{report.scheduledAt ? <DateTime value={report.scheduledAt} /> : '–'}</td>
                  <th scope="row">
                    <Link to={`/reports/${report.interviewId}`}>
                      {report.candidate.fullName}
                      <span className="visually-hidden">, {report.templateName}</span>
                    </Link>
                  </th>
                  <td>
                    {report.engineeringRole.name} <span className={styles.muted}>({report.engineeringRole.seniorityLevel})</span>
                  </td>
                  <td>{report.templateName}</td>
                  <td>{submittedText(report)}</td>
                  <td>{report.hiringDecision ? HIRING_DECISION_LABELS[report.hiringDecision] : <span className={styles.muted}>Not decided</span>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}
