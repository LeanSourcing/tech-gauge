import { request } from '../../shared/api/http'
import { OPTIONS_PAGE_SIZE, toOptions } from '../../shared/api/options'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type {
  ChangeQuestionStatusRequest,
  CompetencyOption,
  CreateQuestionRequest,
  Options,
  Question,
  QuestionQuery,
  QuestionSummary,
  SeniorityLevelOption,
  UpdateQuestionRequest,
} from './types'

// Every question endpoint is for technical administrators only: questions contain expected answers and rubrics.
const PATH = '/questions'

/** Sorted by title, without content. */
export function listQuestions(query: QuestionQuery, signal?: AbortSignal): Promise<PageResponse<QuestionSummary>> {
  return request(PATH, {
    query: {
      search: query.search,
      competencyId: query.competencyId,
      seniorityLevelId: query.seniorityLevelId,
      type: query.type,
      difficulty: query.difficulty,
      status: query.status,
      tag: query.tag,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}

/** With the current content version, including the expected answer and the rubric. */
export function getQuestion(id: string, signal?: AbortSignal): Promise<Question> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** Creates a DRAFT question with content version 1. */
export function createQuestion(body: CreateQuestionRequest): Promise<Question> {
  return request(PATH, { method: 'POST', body })
}

/** Replaces the metadata. A stale `version` is rejected with 409, and so is a change to an archived question. */
export function updateQuestion(id: string, body: UpdateQuestionRequest): Promise<Question> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** A transition the backend does not allow is rejected with 409. */
export function changeQuestionStatus(id: string, body: ChangeQuestionStatusRequest): Promise<Question> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}

/** Seniority levels in display order; `active` limits them to active ones. */
export async function listSeniorityLevelOptions(active: boolean | undefined, signal?: AbortSignal): Promise<Options<SeniorityLevelOption>> {
  const page = await request<PageResponse<SeniorityLevelOption>>('/seniority-levels', {
    query: { active, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, displayOrder, active: isActive }) => ({ id, name, displayOrder, active: isActive }))
}

/** Competencies sorted by name; `active` limits them to active ones. The list never contains evaluation criteria. */
export async function listCompetencyOptions(active: boolean | undefined, signal?: AbortSignal): Promise<Options<CompetencyOption>> {
  const page = await request<PageResponse<CompetencyOption>>('/competencies', {
    query: { active, page: 0, size: OPTIONS_PAGE_SIZE },
    signal,
  })
  return toOptions(page, ({ id, name, category, active: isActive }) => ({ id, name, category, active: isActive }))
}
