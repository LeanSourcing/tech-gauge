import { request } from '../../shared/api/http'
import { OPTIONS_PAGE_SIZE, toOptions, type Options } from '../../shared/api/options'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type {
  Candidate,
  CandidateQuery,
  CandidateSummary,
  CreateCandidateRequest,
  EngineeringRoleOption,
  UpdateCandidateRequest,
} from './types'

const PATH = '/candidates'

/** HR only, like every candidate request. Sorted by name. */
export function listCandidates(query: CandidateQuery, signal?: AbortSignal): Promise<PageResponse<CandidateSummary>> {
  return request(PATH, {
    query: {
      search: query.search,
      engineeringRoleId: query.engineeringRoleId,
      applicationStatus: query.applicationStatus,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}

/** With the internal notes and the applications, newest first. */
export function getCandidate(id: number, signal?: AbortSignal): Promise<Candidate> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** A duplicate email is refused with 409. */
export function createCandidate(body: CreateCandidateRequest): Promise<Candidate> {
  return request(PATH, { method: 'POST', body })
}

/** A stale `version` or a duplicate email is refused with 409. Null optional fields are cleared. */
export function updateCandidate(id: number, body: UpdateCandidateRequest): Promise<Candidate> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Every engineering role, inactive ones too, so that older applications can still be found. Sorted by name. */
export async function listEngineeringRoleOptions(signal?: AbortSignal): Promise<Options<EngineeringRoleOption>> {
  const page = await request<PageResponse<EngineeringRoleOption>>('/engineering-roles', {
    query: { page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, active }) => ({ id, name, active }))
}
