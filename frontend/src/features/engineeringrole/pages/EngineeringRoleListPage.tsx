import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { ActiveBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { useHasRole } from '../../auth/useAuth'
import { listEngineeringRoles, listSeniorityLevelOptions } from '../api'

const FILTERS = { active: ['true', 'false'], seniorityLevelId: isId } as const

/** Every role can list the engineering roles and open their details. */
export function EngineeringRoleListPage() {
  const list = useListParams(FILTERS)
  const admin = useHasRole('TECHNICAL_ADMIN')
  const levels = useAsync((signal) => listSeniorityLevelOptions(undefined, signal), 'all-levels')
  const { active, seniorityLevelId } = list.filters
  const query = {
    search: list.search || undefined,
    active: active === null ? undefined : active === 'true',
    seniorityLevelId: seniorityLevelId ?? undefined,
    page: list.page,
  }
  const roles = useAsync((signal) => listEngineeringRoles(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Engineering roles</h1>
        {admin && (
          <Link to="new" className="secondary">
            New engineering role
          </Link>
        )}
      </div>
      <form role="search" aria-label="Engineering roles" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="role-search">Search</label>
          <input
            id="role-search"
            type="search"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="role-level">Seniority level</label>
          <select
            id="role-level"
            value={seniorityLevelId ?? ''}
            onChange={(event) => list.filter('seniorityLevelId', event.target.value)}
          >
            <option value="">All</option>
            {/* A level from the address that is not in the list yet still shows as selected */}
            {seniorityLevelId && !levels.data?.items.some((level) => String(level.id) === seniorityLevelId) && (
              <option value={seniorityLevelId}>{levels.data ? 'Unknown level' : 'Loading…'}</option>
            )}
            {levels.data?.items.map((level) => (
              <option key={level.id} value={level.id}>
                {level.name}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="role-status">Status</label>
          <select id="role-status" value={active ?? ''} onChange={(event) => list.filter('active', event.target.value)}>
            <option value="">All</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
      </form>
      <PagedList
        result={roles}
        label="engineering roles"
        filtered={list.filtered}
        emptyMessage="There are no engineering roles yet."
        noMatchMessage="No engineering roles match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={roles.status === 'loading'}>
            <caption className="visually-hidden">Engineering roles, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Seniority level</th>
                <th scope="col">Duration</th>
                <th scope="col">Description</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((role) => (
                <tr key={role.id}>
                  <th scope="row">
                    <Link to={String(role.id)}>{role.name}</Link>
                  </th>
                  <td>
                    {role.seniorityLevel.name}
                    {!role.seniorityLevel.active && (
                      <>
                        {' '}
                        <span className={styles.muted}>(inactive)</span>
                      </>
                    )}
                  </td>
                  <td>{role.defaultDurationMinutes} min</td>
                  <td>
                    <div className={styles.clamp}>{role.description}</div>
                  </td>
                  <td>
                    <ActiveBadge active={role.active} />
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
