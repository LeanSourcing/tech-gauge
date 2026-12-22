import { request } from '../../shared/api/http'
import type { Evaluation, EvaluationResults, UpdateEvaluationRequest } from './types'

/**
 * The interviewer's own evaluations (INTERVIEWER only, E8). An interview the caller may not see is answered with 404,
 * as the workspace is.
 */

/** The caller's evaluation of the interview, or null when it is not started (204). */
export async function getMyEvaluation(interviewId: number, signal?: AbortSignal): Promise<Evaluation | null> {
  const found = await request<Evaluation | undefined>(`/interviews/${encodeURIComponent(interviewId)}/evaluations/mine`, { signal })
  return found ?? null
}

/** Starts an empty draft; 409 when the interview has not started or the caller already started one. */
export function startEvaluation(interviewId: number): Promise<Evaluation> {
  return request(`/interviews/${encodeURIComponent(interviewId)}/evaluations`, { method: 'POST' })
}

/** Saves the whole draft; 409 with the stale-version type when it changed elsewhere first. */
export function saveEvaluation(id: number, body: UpdateEvaluationRequest): Promise<Evaluation> {
  return request(`/evaluations/${encodeURIComponent(id)}`, { method: 'PUT', body })
}

/** Submits the evaluation as last saved, which makes it final; 409 when something is missing. */
export function submitEvaluation(id: number, version: number): Promise<Evaluation> {
  return request(`/evaluations/${encodeURIComponent(id)}/submit`, { method: 'POST', body: { version } })
}

/** HR only (S1): the interviewers' progress, the submitted evaluations and the backend's results; any status. */
export function getResults(interviewId: number, signal?: AbortSignal): Promise<EvaluationResults> {
  return request(`/interviews/${encodeURIComponent(interviewId)}/evaluations`, { signal })
}
