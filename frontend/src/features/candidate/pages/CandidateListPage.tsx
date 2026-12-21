import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import candidateStyles from '../candidate.module.css'
import { listCandidates, listEngineeringRoleOptions } from '../api'
import {
  APPLICATION_STATUS_LABELS,
  APPLICATION_STATUS_TONES,
  APPLICATION_STATUSES,
  INACTIVE_SUFFIX,
  type ApplicationStatus,
} from '../types'

const FILTERS = { engineeringRoleId: isId, applicationStatus: APPLICATION_STATUSES } as const

/**
 * HR only. The list carries no phone, profile reference or notes. The role and status filters keep candidates with
 * an application that matches both. Filters, search and page are kept in the address.
 */
export function CandidateListPage() {
  const list = useListParams(FILTERS)
  const roles = useAsync((signal) => listEngineeringRoleOptions(undefined, signal), 'all-roles')
  const { engineeringRoleId, applicationStatus } = list.filters
  const query = {
    search: list.search || undefined,
    engineeringRoleId: engineeringRoleId ? Number(engineeringRoleId) : undefined,
    applicationStatus: (applicationStatus as ApplicationStatus | null) ?? undefined,
    page: list.page,
  }
  const candidates = useAsync((signal) => listCandidates(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Candidates</h1>
        <Link to="new" className="secondary">
          New candidate
        </Link>
      </div>
      <form role="search" aria-label="Candidates" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="candidate-search">Search names and emails</label>
          <input
            id="candidate-search"
            type="search"
            autoComplete="off"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="candidate-role">Applied for</label>
          <select
            id="candidate-role"
            value={engineeringRoleId ?? ''}
            onChange={(event) => list.filter('engineeringRoleId', event.target.value)}
          >
            <option value="">All roles</option>
            {/* A role from the address that is not in the list yet still shows as selected */}
            {engineeringRoleId && !roles.data?.items.some((item) => String(item.id) === engineeringRoleId) && (
              <option value={engineeringRoleId}>{roles.data ? 'Unknown role' : 'Loading…'}</option>
            )}
            {roles.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
                {!item.active && INACTIVE_SUFFIX}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="candidate-status">Application status</label>
          <select
            id="candidate-status"
            value={applicationStatus ?? ''}
            onChange={(event) => list.filter('applicationStatus', event.target.value)}
          >
            <option value="">All</option>
            {APPLICATION_STATUSES.map((value) => (
              <option key={value} value={value}>
                {APPLICATION_STATUS_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
      </form>
      {roles.data?.truncated && <p className={styles.muted}>Only the first 100 engineering roles are listed in the filter.</p>}
      <PagedList
        result={candidates}
        label="candidates"
        filtered={list.filtered}
        emptyMessage="There are no candidates yet."
        noMatchMessage="No candidates match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={candidates.status === 'loading'}>
            <caption className="visually-hidden">Candidates, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Email</th>
                <th scope="col">Applications</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((candidate) => (
                <tr key={candidate.id}>
                  <th scope="row">
                    <Link to={String(candidate.id)}>{candidate.fullName}</Link>
                  </th>
                  <td>{candidate.email}</td>
                  <td>
                    {candidate.applications.length === 0 ? (
                      <span className={styles.muted}>None</span>
                    ) : (
                      <ul className={candidateStyles.applications}>
                        {candidate.applications.map((application) => (
                          <li key={application.id}>
                            {application.engineeringRole.name}
                            {!application.engineeringRole.active && <span className={styles.muted}>{INACTIVE_SUFFIX}</span>}{' '}
                            <StatusBadge tone={APPLICATION_STATUS_TONES[application.status]}>
                              {APPLICATION_STATUS_LABELS[application.status]}
                            </StatusBadge>
                          </li>
                        ))}
                      </ul>
                    )}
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
