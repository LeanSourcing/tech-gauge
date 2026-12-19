import { useState, type FormEvent } from 'react'
import { Link, useSearchParams } from 'react-router'
import { EmptyState } from '../../../shared/components/EmptyState'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { Pagination } from '../../../shared/components/Pagination'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useHasRole } from '../../auth/useAuth'
import { listSeniorityLevels } from '../api'
import styles from './SeniorityLevelListPage.module.css'

const STATUSES = ['true', 'false']

/** The search, the status filter and the page are kept in the URL, so that they survive a reload and can be shared. */
export function SeniorityLevelListPage() {
  const [params, setParams] = useSearchParams()
  const admin = useHasRole('TECHNICAL_ADMIN')
  const search = params.get('search') ?? ''
  const active = STATUSES.includes(params.get('active') ?? '') ? params.get('active') : null
  const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)
  const [searchInput, setSearchInput] = useState(search)
  const [shownSearch, setShownSearch] = useState(search)
  if (search !== shownSearch) {
    // The address changed (for example with the browser's back button): show its search in the box
    setShownSearch(search)
    setSearchInput(search)
  }

  const query = { search: search || undefined, active: active === null ? undefined : active === 'true', page }
  const levels = useAsync((signal) => listSeniorityLevels(query, signal), JSON.stringify(query))

  function update(changes: Record<string, string | null>) {
    const next = new URLSearchParams(params)
    for (const [name, value] of Object.entries(changes)) {
      if (value) {
        next.set(name, value)
      } else {
        next.delete(name)
      }
    }
    setParams(next)
  }

  function handleSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    update({ search: searchInput.trim() || null, page: null })
  }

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
      <form role="search" aria-label="Seniority levels" className={styles.filters} onSubmit={handleSearch}>
        <div className={styles.filter}>
          <label htmlFor="seniority-search">Search</label>
          <input
            id="seniority-search"
            type="search"
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="seniority-status">Status</label>
          <select
            id="seniority-status"
            value={active ?? ''}
            onChange={(event) => update({ active: event.target.value || null, page: null })}
          >
            <option value="">All</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
      </form>
      {levels.status === 'error' ? (
        <ErrorState error={levels.error} onRetry={levels.reload} />
      ) : !levels.data ? (
        <LoadingState label="Loading seniority levels" />
      ) : levels.data.content.length === 0 && levels.data.totalElements > 0 ? (
        <>
          <EmptyState message="This page does not exist." />
          <button type="button" onClick={() => update({ page: null })}>
            Go to the first page
          </button>
        </>
      ) : levels.data.content.length === 0 ? (
        <EmptyState
          message={search || active ? 'No seniority levels match the search.' : 'There are no seniority levels yet.'}
        />
      ) : (
        <>
          <table aria-busy={levels.status === 'loading'}>
            <caption className="visually-hidden">
              Seniority levels, {levels.data.totalElements} in total
            </caption>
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
              {levels.data.content.map((level) => (
                <tr key={level.id}>
                  <td>{level.displayOrder}</td>
                  <td>{level.code}</td>
                  <th scope="row">
                    <Link to={level.id}>{level.name}</Link>
                  </th>
                  <td>{level.description}</td>
                  <td>{level.active ? 'Active' : 'Inactive'}</td>
                </tr>
              ))}
            </tbody>
          </table>
          <Pagination
            page={levels.data.page}
            totalPages={levels.data.totalPages}
            onChange={(next) => update({ page: next > 0 ? String(next) : null })}
          />
        </>
      )}
    </>
  )
}
