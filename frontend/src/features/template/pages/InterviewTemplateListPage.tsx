import { Link } from 'react-router'
import { PagedList } from '../../../shared/components/PagedList'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { LIFECYCLE_STATUSES, STATUS_LABELS, STATUS_TONES } from '../../../shared/domain/lifecycleStatus'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listEngineeringRoleOptions, listInterviewTemplates, listSeniorityLevelOptions } from '../api'
import type { TemplateStatus } from '../types'

const FILTERS = { engineeringRoleId: isId, seniorityLevelId: isId, status: LIFECYCLE_STATUSES } as const

const INACTIVE = ' (inactive)'

/** Technical administrators only. Filters, search and page are kept in the address. */
export function InterviewTemplateListPage() {
  const list = useListParams(FILTERS)
  const roles = useAsync((signal) => listEngineeringRoleOptions(undefined, signal), 'all-roles')
  const levels = useAsync((signal) => listSeniorityLevelOptions(signal), 'all-levels')
  const { engineeringRoleId, seniorityLevelId, status } = list.filters
  const query = {
    search: list.search || undefined,
    engineeringRoleId: engineeringRoleId ?? undefined,
    seniorityLevelId: seniorityLevelId ?? undefined,
    status: (status as TemplateStatus | null) ?? undefined,
    page: list.page,
  }
  const templates = useAsync((signal) => listInterviewTemplates(query, signal), JSON.stringify(query))
  const truncated = roles.data?.truncated || levels.data?.truncated

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Interview templates</h1>
        <Link to="new" className="secondary">
          New interview template
        </Link>
      </div>
      <form role="search" aria-label="Interview templates" className={styles.filters} onSubmit={list.submitSearch}>
        <div className={styles.filter}>
          <label htmlFor="template-search">Search names</label>
          <input
            id="template-search"
            type="search"
            value={list.searchInput}
            onChange={(event) => list.setSearchInput(event.target.value)}
          />
        </div>
        <button type="submit">Search</button>
        <div className={styles.filter}>
          <label htmlFor="template-role">Engineering role</label>
          <select
            id="template-role"
            value={engineeringRoleId ?? ''}
            onChange={(event) => list.filter('engineeringRoleId', event.target.value)}
          >
            <option value="">All</option>
            {/* A role from the address that is not in the list yet still shows as selected */}
            {engineeringRoleId && !roles.data?.items.some((item) => String(item.id) === engineeringRoleId) && (
              <option value={engineeringRoleId}>{roles.data ? 'Unknown role' : 'Loading…'}</option>
            )}
            {roles.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
                {!item.active && INACTIVE}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="template-level">Seniority level</label>
          <select
            id="template-level"
            value={seniorityLevelId ?? ''}
            onChange={(event) => list.filter('seniorityLevelId', event.target.value)}
          >
            <option value="">All</option>
            {seniorityLevelId && !levels.data?.items.some((item) => String(item.id) === seniorityLevelId) && (
              <option value={seniorityLevelId}>{levels.data ? 'Unknown level' : 'Loading…'}</option>
            )}
            {levels.data?.items.map((item) => (
              <option key={item.id} value={item.id}>
                {item.name}
                {!item.active && INACTIVE}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="template-status">Status</label>
          <select id="template-status" value={status ?? ''} onChange={(event) => list.filter('status', event.target.value)}>
            <option value="">All</option>
            {LIFECYCLE_STATUSES.map((value) => (
              <option key={value} value={value}>
                {STATUS_LABELS[value]}
              </option>
            ))}
          </select>
        </div>
      </form>
      {truncated && <p className={styles.muted}>Only the first 100 engineering roles and seniority levels are listed in the filters.</p>}
      <PagedList
        result={templates}
        label="interview templates"
        filtered={list.filtered}
        emptyMessage="There are no interview templates yet."
        noMatchMessage="No interview templates match the search."
        onPage={list.goToPage}
      >
        {(page) => (
          <table aria-busy={templates.status === 'loading'}>
            <caption className="visually-hidden">Interview templates, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Name</th>
                <th scope="col">Engineering role</th>
                <th scope="col">Seniority level</th>
                <th scope="col">Duration</th>
                <th scope="col">Competencies</th>
                <th scope="col">Questions</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((template) => (
                <tr key={template.id}>
                  <th scope="row">
                    <Link to={String(template.id)}>{template.name}</Link>
                  </th>
                  <td>
                    {template.engineeringRole.name}
                    {!template.engineeringRole.active && <span className={styles.muted}>{INACTIVE}</span>}
                  </td>
                  <td>
                    {template.seniorityLevel.name}
                    {!template.seniorityLevel.active && <span className={styles.muted}>{INACTIVE}</span>}
                  </td>
                  <td>{template.durationMinutes} min</td>
                  <td>{template.competencyCount}</td>
                  <td>{template.questionCount}</td>
                  <td>
                    <StatusBadge tone={STATUS_TONES[template.status]}>{STATUS_LABELS[template.status]}</StatusBadge>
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
