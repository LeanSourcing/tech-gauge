import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { tokens } from '../../../test/fixtures'
import type { AuditEntry } from '../types'

/** Test support for the audit log: entries and an in-memory backend with `AuditLogService`'s rules. */

export const ADA = { id: 1, firstName: 'Ada', lastName: 'Lovelace' }
export const GRACE = { id: 2, firstName: 'Grace', lastName: 'Hopper' }

export function entries(): AuditEntry[] {
  return [
    {
      id: 14,
      occurredAt: '2026-12-24T15:00:00Z',
      actor: ADA,
      action: 'QUESTION_UPDATED',
      entityType: 'QUESTION',
      entityId: 20,
      requestId: 'req-14',
      details: { changed: ['difficulty', 'tags'] },
    },
    {
      id: 13,
      occurredAt: '2026-12-23T10:00:00Z',
      actor: GRACE,
      action: 'CANDIDATE_UPDATED',
      entityType: 'CANDIDATE',
      entityId: 7,
      requestId: 'req-13',
      details: { changed: ['phone', 'internalNotes'] },
    },
    {
      id: 12,
      occurredAt: '2026-12-22T09:00:00Z',
      actor: GRACE,
      action: 'CANDIDATE_CREATED',
      entityType: 'CANDIDATE',
      entityId: 7,
      requestId: 'req-12',
      details: null,
    },
    {
      id: 11,
      occurredAt: '2026-12-01T08:00:00Z',
      actor: null,
      action: 'FIRST_ADMINISTRATOR_CREATED',
      entityType: 'USER',
      entityId: 1,
      requestId: null,
      details: { roles: ['TECHNICAL_ADMIN'] },
    },
  ]
}

/**
 * The backend's filters (actor, action, record type and ID, `from` inclusive and `to` exclusive), newest first unless
 * `direction=ASC`, in pages of `size`; technical administrators only.
 */
export function auditBackend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  stored: AuditEntry[] = entries(),
  override: (request: RecordedRequest) => Response | undefined = () => undefined,
) {
  return stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/audit-logs') {
      if (!roles.includes('TECHNICAL_ADMIN')) {
        return problemResponse(403, 'Access denied.')
      }
      const q = request.query
      const number = (name: string) => (q.get(name) === null ? null : Number(q.get(name)))
      const from = q.get('from')
      const to = q.get('to')
      const matching = stored
        .filter((entry) => number('actorUserId') === null || entry.actor?.id === number('actorUserId'))
        .filter((entry) => q.get('action') === null || entry.action === q.get('action'))
        .filter((entry) => q.get('entityType') === null || entry.entityType === q.get('entityType'))
        .filter((entry) => number('entityId') === null || entry.entityId === number('entityId'))
        .filter((entry) => from === null || new Date(entry.occurredAt) >= new Date(from))
        .filter((entry) => to === null || new Date(entry.occurredAt) < new Date(to))
        .sort((a, b) => (q.get('direction') === 'ASC' ? 1 : -1) * a.occurredAt.localeCompare(b.occurredAt))
      const size = number('size') ?? 20
      const pageNumber = number('page') ?? 0
      return jsonResponse(200, {
        content: matching.slice(pageNumber * size, (pageNumber + 1) * size),
        page: pageNumber,
        size,
        totalElements: matching.length,
        totalPages: Math.ceil(matching.length / size),
      })
    }
    return problemResponse(404, 'Not found.')
  })
}
