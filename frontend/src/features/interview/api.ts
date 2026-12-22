import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type { ChangeInterviewStatusRequest, Interview, InterviewerOption, InterviewQuery, InterviewSummary } from './types'

const PATH = '/interviews'

/** HR only, like every request here. Sorted by time; interviews without a time come last. */
export function listInterviews(query: InterviewQuery, signal?: AbortSignal): Promise<PageResponse<InterviewSummary>> {
  return request(PATH, {
    query: {
      status: query.status,
      candidateId: query.candidateId,
      interviewerUserId: query.interviewerUserId,
      from: query.from,
      to: query.to,
      sort: 'scheduledAt',
      direction: query.direction,
      page: query.page,
      size: PAGE_SIZE,
    },
    signal,
  })
}

/** With the copied competencies and questions, never the questions' content. */
export function getInterview(id: number, signal?: AbortSignal): Promise<Interview> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { signal })
}

/** A change the backend does not allow, or whose conditions are not met, is refused with 409. */
export function changeInterviewStatus(id: number, body: ChangeInterviewStatusRequest): Promise<Interview> {
  return request(`${PATH}/${encodeURIComponent(id)}/status`, { method: 'PATCH', body })
}

/** The users who can be assigned: active, with the INTERVIEWER role. Not paged. */
export function listInterviewerOptions(signal?: AbortSignal): Promise<InterviewerOption[]> {
  return request(`${PATH}/interviewer-options`, { signal })
}
