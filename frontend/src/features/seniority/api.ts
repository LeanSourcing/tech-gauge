import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type { SeniorityLevel, SeniorityLevelQuery } from './types'

/** Sorted by display order. Every application role may read the levels. */
export function listSeniorityLevels(query: SeniorityLevelQuery, signal?: AbortSignal): Promise<PageResponse<SeniorityLevel>> {
  return request('/seniority-levels', {
    query: { search: query.search, active: query.active, page: query.page, size: PAGE_SIZE },
    signal,
  })
}
