import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type { AuditEntry, AuditQuery } from './types'

/** Technical administrators only. Newest first unless `direction=ASC`. */
export function listAuditEntries(query: AuditQuery, signal?: AbortSignal): Promise<PageResponse<AuditEntry>> {
  return request('/audit-logs', {
    query: {
      actorUserId: query.actorUserId,
      action: query.action,
      entityType: query.entityType,
      entityId: query.entityId,
      from: query.from,
      to: query.to,
      sort: 'occurredAt',
      direction: query.direction,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}
