import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { ActiveBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { useHasRole } from '../../auth/useAuth'
import { listCompetencies } from '../api'
import { CATEGORY_LABELS, COMPETENCY_CATEGORIES, type CompetencyCategory } from '../types'

const FILTERS = { active: ['true', 'false'], category: COMPETENCY_CATEGORIES } as const

/**
 * Every role can list competencies. Only technical administrators open the details, which contain the evaluation
 * criteria, so only they get links.
 */
export function CompetencyListPage() {
  const list = useListParams(FILTERS)
  const admin = useHasRole('TECHNICAL_ADMIN')
  const { active, category } = list.filters
  const query = {
    search: list.search || undefined,
    active: active === null ? undefined : active === 'true',
    category: (category ?? undefined) as CompetencyCategory | undefined,
    page: list.page,
  }
  const competencies = useAsync((signal) => listCompetencies(query, signal), JSON.stringify(query))

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Competencies</h1>
        {admin && (
          <Link to="new" className="secondary">
            New competency
          </Link>
        )}
      </div>
      <form role="search" aria-label="Competencies" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="competency-search">Search</label>
          <input
            id="competency-search"
            type="search"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="competency-category">Category</label>
          <select
            id="competency-category"
            value={category ?? ''}
            onChange={(event) => list.filter('category', event.target.value)}
          >
            <option value="">All</option>
            {COMPETENCY_CATEGORIES.map((value) => (
              <option key={value} value={value}>
                {CATEGORY_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="competency-status">Status</label>
          <select id="competency-status" value={active ?? ''} onChange={(event) => list.filter('active', event.target.value)}>
            <option value="">All</option>
            <option value="true">Active</option>
            <option value="false">Inactive</option>
          </select>
        </div>
      </form>
      <PagedList
        result={competencies}
        label="competencies"
        filtered={list.filtered}
        emptyMessage="There are no competencies yet."
        noMatchMessage="No competencies match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={competencies.status === 'loading'}>
            <caption className="visually-hidden">Competencies, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Category</th>
                <th scope="col">Description</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((competency) => (
                <tr key={competency.id}>
                  <th scope="row">{admin ? <Link to={String(competency.id)}>{competency.name}</Link> : competency.name}</th>
                  <td>{CATEGORY_LABELS[competency.category]}</td>
                  <td>
                    <div className={styles.clamp}>{competency.description}</div>
                  </td>
                  <td>
                    <ActiveBadge active={competency.active} />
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
