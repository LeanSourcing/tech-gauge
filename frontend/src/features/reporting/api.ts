import { request } from '../../shared/api/http'
import type { PageResponse } from '../../shared/api/pagination'
import { PAGE_SIZE } from '../../shared/config'
import type { HiringDecision, InterviewReport, RecordHiringDecisionRequest, ReportQuery, ReportSummary } from './types'

/**
 * HR for any interview, a hiring manager for the interviews they are assigned to. Anyone else is answered with 404,
 * so that the interview's existence is not revealed; an interview that is not completed with 409.
 */
export function getReport(interviewId: number, signal?: AbortSignal): Promise<InterviewReport> {
  return request(`/interviews/${encodeURIComponent(interviewId)}/report`, { signal })
}

/** Hiring managers only: the completed interviews they are assigned to, newest first unless asked otherwise. */
export function listReports(query: ReportQuery, signal?: AbortSignal): Promise<PageResponse<ReportSummary>> {
  return request('/reports', {
    query: { sort: 'scheduledAt', direction: query.direction, page: query.page, size: PAGE_SIZE },
    signal,
  })
}

/**
 * One of the interview's hiring managers, once, for a completed interview (RPT H2-H4): 404 for anyone else, 409 when
 * the interview is not completed or a decision is already recorded. The decision cannot be changed.
 */
export function recordHiringDecision(interviewId: number, body: RecordHiringDecisionRequest): Promise<HiringDecision> {
  return request(`/interviews/${encodeURIComponent(interviewId)}/hiring-decision`, { method: 'POST', body })
}
