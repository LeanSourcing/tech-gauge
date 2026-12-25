import { Link } from 'react-router'
import { DateTime } from '../../../shared/components/DateTime'
import { PagedList } from '../../../shared/components/PagedList'
import { isDay, startOfDay } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { isId } from '../../../shared/hooks/useIdParam'
import { useListParams } from '../../../shared/hooks/useListParams'
import styles from '../../../shared/styles/pages.module.css'
import { listAuditEntries } from '../api'
import auditStyles from '../audit.module.css'
import {
  AUDIT_ACTION_CODES,
  AUDIT_ACTIONS,
  AUDIT_ENTITY_LABELS,
  AUDIT_ENTITY_TYPES,
  actionLabel,
  actorName,
  detailLines,
  entityLabel,
  recordPath,
  type AuditActor,
  type AuditEntry,
  type AuditQuery,
} from '../types'

const FILTERS = {
  action: AUDIT_ACTION_CODES,
  entityType: AUDIT_ENTITY_TYPES,
  entityId: isId,
  actorUserId: isId,
  from: isDay,
  to: isDay,
  direction: ['ASC'],
} as const

/**
 * Technical administrators only (AUD O1-O10). Filters, order and page are kept in the address. The actor and the
 * record are chosen from a row; the dates are whole days in the browser's time zone, sent as instants, the end date
 * included. Reading the log is not recorded.
 */
export function AuditLogPage() {
  const list = useListParams(FILTERS)
  const { action, entityType, entityId, actorUserId, from, to, direction } = list.filters
  const invalidRange = from !== null && to !== null && to < from
  // The order is not a filter, and a record ID counts only with its type
  const filtered = [action, entityType, actorUserId, from, to].some((value) => value !== null)
  const query: AuditQuery = {
    action: action ?? undefined,
    entityType: entityType ?? undefined,
    entityId: entityType && entityId ? Number(entityId) : undefined,
    actorUserId: actorUserId ? Number(actorUserId) : undefined,
    from: from ? startOfDay(from) : undefined,
    to: to ? startOfDay(to, 1) : undefined,
    direction: direction === 'ASC' ? 'ASC' : undefined,
    page: list.page,
  }
  const filters = {
    actor: (id: number) => list.setFilters({ actorUserId: String(id) }),
    record: (type: string, id: number) => list.setFilters({ entityType: type, entityId: String(id) }),
  }
  const clearActor = () => list.filter('actorUserId', '')
  const clearRecord = () => list.setFilters({ entityType: '', entityId: '' })

  return (
    <>
      <div className={styles.heading}>
        <h1 tabIndex={-1}>Audit log</h1>
      </div>
      <form role="search" aria-label="Audit log" className={styles.filters} onSubmit={(event) => event.preventDefault()}>
        <div className={styles.filter}>
          <label htmlFor="audit-action">Action</label>
          <select id="audit-action" value={action ?? ''} onChange={(event) => list.filter('action', event.target.value)}>
            <option value="">All actions</option>
            {AUDIT_ENTITY_TYPES.map((type) => (
              <optgroup key={type} label={AUDIT_ENTITY_LABELS[type]}>
                {AUDIT_ACTIONS.filter((item) => item.entityType === type).map((item) => (
                  <option key={item.code} value={item.code}>
                    {item.label}
                  </option>
                ))}
              </optgroup>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="audit-record-type">Record type</label>
          <select
            id="audit-record-type"
            value={entityType ?? ''}
            // Another type drops the record chosen from a row: its ID belongs to the old type
            onChange={(event) => list.setFilters({ entityType: event.target.value, entityId: '' })}
          >
            <option value="">All records</option>
            {AUDIT_ENTITY_TYPES.map((type) => (
              <option key={type} value={type}>
                {AUDIT_ENTITY_LABELS[type]}
              </option>
            ))}
          </select>
        </div>
        <div className={styles.filter}>
          <label htmlFor="audit-from">From</label>
          <input id="audit-from" type="date" value={from ?? ''} onChange={(event) => list.filter('from', event.target.value)} />
        </div>
        <div className={styles.filter}>
          <label htmlFor="audit-to">To</label>
          <input id="audit-to" type="date" value={to ?? ''} onChange={(event) => list.filter('to', event.target.value)} />
        </div>
        <div className={styles.filter}>
          <label htmlFor="audit-order">Order</label>
          <select id="audit-order" value={direction ?? ''} onChange={(event) => list.filter('direction', event.target.value)}>
            <option value="">Newest first</option>
            <option value="ASC">Oldest first</option>
          </select>
        </div>
      </form>
      {invalidRange ? (
        <>
          <FilterNotices query={query} onClearActor={clearActor} onClearRecord={clearRecord} />
          <p role="alert" className={styles.error}>
            The end date is before the start date.
          </p>
        </>
      ) : (
        <AuditResults
          query={query}
          filtered={filtered}
          onPage={list.goToPage}
          onActor={filters.actor}
          onRecord={filters.record}
          onClearActor={clearActor}
          onClearRecord={clearRecord}
        />
      )}
    </>
  )
}

interface AuditResultsProps {
  query: AuditQuery
  filtered: boolean
  onPage: (page: number) => void
  onActor: (id: number) => void
  onRecord: (type: string, id: number) => void
  onClearActor: () => void
  onClearRecord: () => void
}

function AuditResults({ query, filtered, onPage, onActor, onRecord, onClearActor, onClearRecord }: AuditResultsProps) {
  const entries = useAsync((signal) => listAuditEntries(query, signal), JSON.stringify(query))
  // The actor's name is not in the address: it comes from the results, when there are any
  const actor = entries.data?.content.find((entry) => entry.actor?.id === query.actorUserId)?.actor ?? undefined
  return (
    <>
      <FilterNotices query={query} actor={actor} onClearActor={onClearActor} onClearRecord={onClearRecord} />
      <PagedList
        result={entries}
        label="audit entries"
        filtered={filtered}
        emptyMessage="There are no audit entries yet."
        noMatchMessage="No entries match the filters."
        onPage={onPage}
      >
        {(page) => (
          <table aria-busy={entries.status === 'loading'}>
            <caption className="visually-hidden">Audit entries, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Time</th>
                <th scope="col">Who</th>
                <th scope="col">Action</th>
                <th scope="col">Record</th>
                <th scope="col">Details</th>
                <th scope="col">Request ID</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((entry) => (
                <AuditRow key={entry.id} entry={entry} query={query} onActor={onActor} onRecord={onRecord} />
              ))}
            </tbody>
          </table>
        )}
      </PagedList>
    </>
  )
}

interface FilterNoticesProps {
  query: AuditQuery
  actor?: AuditActor
  onClearActor: () => void
  onClearRecord: () => void
}

/** The actor and the record chosen from a row, each with a button that clears it. */
function FilterNotices({ query, actor, onClearActor, onClearRecord }: FilterNoticesProps) {
  return (
    <>
      {query.actorUserId !== undefined && (
        <p className={auditStyles.filterNotice}>
          {actor ? `Showing the entries of ${actorName(actor)}.` : 'Showing the entries of one user.'}{' '}
          <button type="button" className="secondary" onClick={onClearActor}>
            Show everyone
          </button>
        </p>
      )}
      {query.entityType !== undefined && query.entityId !== undefined && (
        <p className={auditStyles.filterNotice}>
          Showing the history of {entityLabel(query.entityType)} {query.entityId}.{' '}
          <button type="button" className="secondary" onClick={onClearRecord}>
            Show every record
          </button>
        </p>
      )}
    </>
  )
}

interface AuditRowProps {
  entry: AuditEntry
  query: AuditQuery
  onActor: (id: number) => void
  onRecord: (type: string, id: number) => void
}

function AuditRow({ entry, query, onActor, onRecord }: AuditRowProps) {
  const record = `${entityLabel(entry.entityType)} ${entry.entityId}`
  const path = recordPath(entry.entityType, entry.entityId)
  const lines = detailLines(entry.details, entry.action)
  const actorShown = entry.actor !== null && entry.actor.id === query.actorUserId
  const recordShown = entry.entityType === query.entityType && entry.entityId === query.entityId
  return (
    <tr>
      <th scope="row">
        <DateTime value={entry.occurredAt} />
      </th>
      <td>
        {entry.actor && !actorShown ? (
          <button
            type="button"
            className={auditStyles.rowFilter}
            aria-label={`Show only the entries of ${actorName(entry.actor)}`}
            onClick={() => entry.actor && onActor(entry.actor.id)}
          >
            {actorName(entry.actor)}
          </button>
        ) : (
          <span className={entry.actor ? undefined : styles.muted}>{actorName(entry.actor)}</span>
        )}
      </td>
      <td>{actionLabel(entry.action)}</td>
      <td>
        {path ? <Link to={path}>{record}</Link> : record}
        {!recordShown && (
          <>
            <br />
            <button
              type="button"
              className={`${auditStyles.rowFilter} ${auditStyles.small}`}
              aria-label={`Show the history of ${record}`}
              onClick={() => onRecord(entry.entityType, entry.entityId)}
            >
              History
            </button>
          </>
        )}
      </td>
      <td>
        {lines.length > 0 ? (
          <ul className={auditStyles.details}>
            {lines.map((line) => (
              <li key={line}>{line}</li>
            ))}
          </ul>
        ) : (
          <span className={styles.muted}>None</span>
        )}
      </td>
      <td>{entry.requestId ? <span className={auditStyles.requestId}>{entry.requestId}</span> : <span className={styles.muted}>None</span>}</td>
    </tr>
  )
}
