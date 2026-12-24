import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type {
  AssignedInterview,
  AssignedInterviewQuery,
  CandidateForInterview,
  ChangeInterviewStatusRequest,
  CreateInterviewRequest,
  Interview,
  InterviewerOption,
  InterviewWorkspace,
  InterviewQuery,
  InterviewSummary,
  ReplaceHiringManagersRequest,
  ReplaceInterviewersRequest,
  TemplateOption,
  UpdateInterviewRequest,
} from './types'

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

/** The active templates for the application's role, by name. */
export function listTemplateOptions(applicationId: number, signal?: AbortSignal): Promise<TemplateOption[]> {
  return request(`${PATH}/template-options`, { query: { applicationId }, signal })
}

/**
 * The candidate whose application the interview is for; HR only, like the candidate screens. The full record comes
 * back, contact details included, though only the name and the applications are read (review of Step 31).
 */
export function getCandidateForInterview(candidateId: number, signal?: AbortSignal): Promise<CandidateForInterview> {
  return request(`/candidates/${encodeURIComponent(candidateId)}`, { signal })
}

/** Creates a draft with its own copy of the template. The application must be new or in process (409). */
export function createInterview(body: CreateInterviewRequest): Promise<Interview> {
  return request(PATH, { method: 'POST', body })
}

/** Drafts and scheduled interviews only. A changed time must be in the future; a scheduled one keeps a time. */
export function updateInterview(id: number, body: UpdateInterviewRequest): Promise<Interview> {
  return request(`${PATH}/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Replaces the list. New users must be available; those who stay are kept even if they no longer are. */
export function replaceInterviewers(id: number, body: ReplaceInterviewersRequest): Promise<Interview> {
  return request(`${PATH}/${encodeURIComponent(id)}/interviewers`, { method: 'PUT', body })
}

/** The users who can be assigned as hiring managers: active, with the HIRING_MANAGER role. Not paged. */
export function listHiringManagerOptions(signal?: AbortSignal): Promise<InterviewerOption[]> {
  return request(`${PATH}/hiring-manager-options`, { signal })
}

/**
 * Replaces the hiring managers, who read the interview's report; any status but cancelled (409). As for the
 * interviewers, new users must be available and those who stay are kept.
 */
export function replaceHiringManagers(id: number, body: ReplaceHiringManagersRequest): Promise<Interview> {
  return request(`${PATH}/${encodeURIComponent(id)}/hiring-managers`, { method: 'PUT', body })
}

/** Interviewers only: the interviews assigned to the caller, scheduled, started or completed. */
export function listAssignedInterviews(query: AssignedInterviewQuery, signal?: AbortSignal): Promise<PageResponse<AssignedInterview>> {
  return request(`${PATH}/assigned-to-me`, {
    query: { status: query.status, sort: 'scheduledAt', direction: query.direction, page: query.page, size: PAGE_SIZE },
    signal,
  })
}

/** Assigned interviewers only; any other interview is answered with 404, so that its existence is not revealed. */
export function getWorkspace(id: number, signal?: AbortSignal): Promise<InterviewWorkspace> {
  return request(`${PATH}/${encodeURIComponent(id)}/workspace`, { signal })
}
