import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { ActiveBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { useHasRole } from '../../auth/useAuth'
import { listSeniorityLevels } from '../api'

const FILTERS = { active: ['true', 'false'] } as const

/** The search, the status filter and the page are kept in the URL, so that they survive a reload and can be shared. */
export function SeniorityLevelListPage() {
  const list = useListParams(FILTERS)
  const admin = useHasRole('TECHNICAL_ADMIN')
  const { active } = list.filters
  const query = { search: list.search || undefined, active: active === null ? undefined : active === 'true', page: list.page }
  const levels = useAsync((signal) => listSeniorityLevels(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Seniority levels</h1>
        {admin && (
          <Link to="new" className="secondary">
            New seniority level
          </Link>
        )}
      </div>
      <form role="search" aria-label="Seniority levels" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="seniority-search">Search</label>
          <input
            id="seniority-search"
            type="search"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="seniority-status">Status</label>
          <select id="seniority-status" value={active ?? ''} onChange={(event) => list.filter('active', event.target.value)}>
            <option value="">All</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
      </form>
      <PagedList
        result={levels}
        label="seniority levels"
        filtered={list.filtered}
        emptyMessage="There are no seniority levels yet."
        noMatchMessage="No seniority levels match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={levels.status === 'loading'}>
            <caption className="visually-hidden">Seniority levels, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Order</th>
                <th scope="col">Code</th>
                <th scope="col">Name</th>
                <th scope="col">Description</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((level) => (
                <tr key={level.id}>
                  <td>{level.displayOrder}</td>
                  <td>{level.code}</td>
                  <th scope="row">
                    <Link to={String(level.id)}>{level.name}</Link>
                  </th>
                  <td>
                    <div className={styles.clamp}>{level.description}</div>
                  </td>
                  <td>
                    <ActiveBadge active={level.active} />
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
