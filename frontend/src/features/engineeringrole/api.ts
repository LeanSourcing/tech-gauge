import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import type { ChangeStatusRequest } from '../../shared/api/status'
import { PAGE_SIZE } from '../../shared/config'
import type {
  CompetencyOption,
  CreateEngineeringRoleRequest,
  EngineeringRole,
  EngineeringRoleQuery,
  EngineeringRoleSummary,
  Option,
  Options,
  ReplaceRoleCompetenciesRequest,
  UpdateEngineeringRoleRequest,
} from './types'

const PATH = '/engineering-roles'
/** The largest page the backend returns. Enough for seniority levels and competencies for the foreseeable future. */
const OPTIONS_PAGE_SIZE = 100

/** Sorted by name. Every application role may read roles. */
export function listEngineeringRoles(query: EngineeringRoleQuery, signal?: AbortSignal): Promise<PageResponse<EngineeringRoleSummary>> {
  return request(PATH, {
    query: {
      search: query.search,
      active: query.active,
      seniorityLevelId: query.seniorityLevelId,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}

/** With the competencies in display order. Every application role may read it. */
export function getEngineeringRole(id: string, signal?: AbortSignal): Promise<EngineeringRole> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** Technical administrators only. The role starts inactive, without competencies. */
export function createEngineeringRole(body: CreateEngineeringRoleRequest): Promise<EngineeringRole> {
  return request(PATH, { method: 'POST', body })
}

/** Technical administrators only. A stale `version` is rejected with 409. */
export function updateEngineeringRole(id: string, body: UpdateEngineeringRoleRequest): Promise<EngineeringRole> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Technical administrators only. Activation is refused (409) unless the weights total 100. */
export function changeEngineeringRoleStatus(id: string, body: ChangeStatusRequest): Promise<EngineeringRole> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}

/** Technical administrators only. Replaces the whole set and increments the role's version. */
export function replaceRoleCompetencies(id: string, body: ReplaceRoleCompetenciesRequest): Promise<EngineeringRole> {
  return request(`${PATH}/${encodeURIComponent(id)}/competencies`, { method: 'PUT', body })
}

/** Seniority levels for selection and filtering, in display order. `active` limits them to active ones. */
export async function listSeniorityLevelOptions(active: boolean | undefined, signal?: AbortSignal): Promise<Options<Option>> {
  const page = await request<PageResponse<Option>>('/seniority-levels', {
    query: { active, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return { items: page.content.map(({ id, name }) => ({ id, name })), truncated: page.totalElements > page.content.length }
}

/** Active competencies that can be added to a role, sorted by name. */
export async function listActiveCompetencyOptions(signal?: AbortSignal): Promise<Options<CompetencyOption>> {
  const page = await request<PageResponse<CompetencyOption>>('/competencies', {
    query: { active: true, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return {
    items: page.content.map(({ id, name, category }) => ({ id, name, category })),
    truncated: page.totalElements > page.content.length,
  }
}
