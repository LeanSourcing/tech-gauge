import { request } from '../../shared/api/http'
import { OPTIONS_PAGE_SIZE, toOptions } from '../../shared/api/options'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type {
  ChangeTemplateStatusRequest,
  CompetencyOption,
  CreateInterviewTemplateRequest,
  EngineeringRoleOption,
  InterviewTemplate,
  InterviewTemplateQuery,
  InterviewTemplateSummary,
  Options,
  QuestionCandidate,
  QuestionCandidateQuery,
  ReplaceTemplateCompetenciesRequest,
  ReplaceTemplateQuestionsRequest,
  SeniorityLevelOption,
  UpdateInterviewTemplateRequest,
} from './types'

const PATH = '/interview-templates'

/** Technical administrators only, like every template request. Sorted by name. */
export function listInterviewTemplates(
  query: InterviewTemplateQuery,
  signal?: AbortSignal,
): Promise<PageResponse<InterviewTemplateSummary>> {
  return request(PATH, {
    query: {
      search: query.search,
      engineeringRoleId: query.engineeringRoleId,
      seniorityLevelId: query.seniorityLevelId,
      status: query.status,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}

/** With competencies and questions in display order, and what prevents activation. Never the questions' content. */
export function getInterviewTemplate(id: number, signal?: AbortSignal): Promise<InterviewTemplate> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** The template starts as a draft, with the competencies of its role copied. */
export function createInterviewTemplate(body: CreateInterviewTemplateRequest): Promise<InterviewTemplate> {
  return request(PATH, { method: 'POST', body })
}

/** A stale `version` is rejected with 409; so is a change to an archived template. */
export function updateInterviewTemplate(id: number, body: UpdateInterviewTemplateRequest): Promise<InterviewTemplate> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Activation is refused (409) with the reasons while the template is incomplete. */
export function changeInterviewTemplateStatus(id: number, body: ChangeTemplateStatusRequest): Promise<InterviewTemplate> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}

/** Engineering roles to choose or filter by, sorted by name. `active` limits them to active ones. */
export async function listEngineeringRoleOptions(
  active: boolean | undefined,
  signal?: AbortSignal,
): Promise<Options<EngineeringRoleOption>> {
  const page = await request<
    PageResponse<{ id: number; name: string; seniorityLevel: { name: string }; defaultDurationMinutes: number; active: boolean }>
  >('/engineering-roles', { query: { active, page: 0, size: OPTIONS_PAGE_SIZE }, signal })
  return toOptions(page, ({ id, name, seniorityLevel, defaultDurationMinutes, active: isActive }) => ({
    id,
    name,
    seniorityLevelName: seniorityLevel.name,
    defaultDurationMinutes,
    active: isActive,
  }))
}

/** Seniority levels to filter by, active or not, in display order. */
export async function listSeniorityLevelOptions(signal?: AbortSignal): Promise<Options<SeniorityLevelOption>> {
  const page = await request<PageResponse<SeniorityLevelOption>>('/seniority-levels', {
    query: { page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, active }) => ({ id, name, active }))
}

/** Replaces the whole set. A stale `version` is rejected with 409; an active template must stay complete (400). */
export function replaceTemplateCompetencies(id: number, body: ReplaceTemplateCompetenciesRequest): Promise<InterviewTemplate> {
  return request(`${PATH}/${encodeURIComponent(id)}/competencies`, { method: 'PUT', body })
}

/** Replaces the whole list. A stale `version` is rejected with 409; an active template must stay complete (400). */
export function replaceTemplateQuestions(id: number, body: ReplaceTemplateQuestionsRequest): Promise<InterviewTemplate> {
  return request(`${PATH}/${encodeURIComponent(id)}/questions`, { method: 'PUT', body })
}

/** Active competencies to add, sorted by name. */
export async function listActiveCompetencyOptions(signal?: AbortSignal): Promise<Options<CompetencyOption>> {
  const page = await request<PageResponse<CompetencyOption>>('/competencies', {
    query: { active: true, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, category }) => ({ id, name, category }))
}

/** Active questions of one competency, sorted by title, without content. */
export async function listQuestionCandidates(
  query: QuestionCandidateQuery,
  signal?: AbortSignal,
): Promise<PageResponse<QuestionCandidate>> {
  const page = await request<PageResponse<QuestionCandidate>>('/questions', {
    query: {
      competencyId: query.competencyId,
      seniorityLevelId: query.seniorityLevelId,
      search: query.search,
      status: 'ACTIVE',
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
  // Only what the picker shows; the list items carry more
  return {
    ...page,
    content: page.content.map(({ id, title, competency, type, difficulty, estimatedDurationMinutes, currentVersionNumber }) => ({
      id,
      title,
      competency,
      type,
      difficulty,
      estimatedDurationMinutes,
      currentVersionNumber,
    })),
  }
}
