import { request } from '../../shared/api/http'
import { OPTIONS_PAGE_SIZE, toOptions, type Options } from '../../shared/api/options'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type {
  AddApplicationRequest,
  Candidate,
  ChangeApplicationStatusRequest,
  CandidateQuery,
  CandidateSummary,
  CreateCandidateRequest,
  EngineeringRoleOption,
  UpdateApplicationRequest,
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

/** Starts as NEW. A second open application for the role, or an inactive role, is refused. Returns the candidate. */
export function addApplication(candidateId: number, body: AddApplicationRequest): Promise<Candidate> {
  return request(`${PATH}/${encodeURIComponent(candidateId)}/applications`, { method: 'POST', body })
}

/** Open applications only; the role only while NEW. Returns the candidate. */
export function updateApplication(candidateId: number, applicationId: number, body: UpdateApplicationRequest): Promise<Candidate> {
  return request(`${PATH}/${encodeURIComponent(candidateId)}/applications/${encodeURIComponent(applicationId)}`, {
    method: 'PUT',
    body,
  })
}

/** A change the backend does not allow is refused with 409. Returns the candidate. */
export function changeApplicationStatus(
  candidateId: number,
  applicationId: number,
  body: ChangeApplicationStatusRequest,
): Promise<Candidate> {
  return request(`${PATH}/${encodeURIComponent(candidateId)}/applications/${encodeURIComponent(applicationId)}/status`, {
    method: 'PATCH',
    body,
  })
}

/**
 * Engineering roles, sorted by name. Without `active`, inactive ones too, so that older applications can still be
 * found; with `active`, those a new application can choose.
 */
export async function listEngineeringRoleOptions(active?: boolean, signal?: AbortSignal): Promise<Options<EngineeringRoleOption>> {
  const page = await request<PageResponse<EngineeringRoleOption>>('/engineering-roles', {
    query: { active, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, active }) => ({ id, name, active }))
}
