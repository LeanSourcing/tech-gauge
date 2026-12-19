import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import type { ChangeStatusRequest } from '../../shared/api/status'
import { PAGE_SIZE } from '../../shared/config'
import type { CreateSeniorityLevelRequest, SeniorityLevel, SeniorityLevelQuery, UpdateSeniorityLevelRequest } from './types'

const PATH = '/seniority-levels'

/** Sorted by display order. Every application role may read the levels. */
export function listSeniorityLevels(query: SeniorityLevelQuery, signal?: AbortSignal): Promise<PageResponse<SeniorityLevel>> {
  return request(PATH, {
    query: { search: query.search, active: query.active, page: query.page, size: PAGE_SIZE },
    signal,
  })
}

export function getSeniorityLevel(id: string, signal?: AbortSignal): Promise<SeniorityLevel> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** Technical administrators only. */
export function createSeniorityLevel(body: CreateSeniorityLevelRequest): Promise<SeniorityLevel> {
  return request(PATH, { method: 'POST', body })
}

/** Technical administrators only. A stale `version` is rejected with 409. */
export function updateSeniorityLevel(id: string, body: UpdateSeniorityLevelRequest): Promise<SeniorityLevel> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Technical administrators only. */
export function changeSeniorityLevelStatus(id: string, body: ChangeStatusRequest): Promise<SeniorityLevel> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}
