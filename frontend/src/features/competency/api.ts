import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import type { ChangeStatusRequest } from '../../shared/api/status'
import { PAGE_SIZE } from '../../shared/config'
import type { Competency, CompetencyQuery, CompetencySummary, CreateCompetencyRequest, UpdateCompetencyRequest } from './types'

const PATH = '/competencies'

/** Sorted by name. Every application role may list competencies; the list never contains evaluation criteria. */
export function listCompetencies(query: CompetencyQuery, signal?: AbortSignal): Promise<PageResponse<CompetencySummary>> {
  return request(PATH, {
    query: { search: query.search, active: query.active, category: query.category, page: query.page, size: PAGE_SIZE },
    signal,
  })
}

/** The details with the evaluation criteria. Technical administrators only. */
export function getCompetency(id: string, signal?: AbortSignal): Promise<Competency> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** Technical administrators only. */
export function createCompetency(body: CreateCompetencyRequest): Promise<Competency> {
  return request(PATH, { method: 'POST', body })
}

/** Technical administrators only. A stale `version` is rejected with 409. */
export function updateCompetency(id: string, body: UpdateCompetencyRequest): Promise<Competency> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Technical administrators only. */
export function changeCompetencyStatus(id: string, body: ChangeStatusRequest): Promise<Competency> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}
