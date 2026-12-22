import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import {
  INTERVIEW_STATUS_CHANGES,
  type EngineeringRoleReference,
  type Interview,
  type Interviewer,
  type InterviewerOption,
  type InterviewStatus,
  type InterviewSummary,
} from '../types'

/** Test support for the interview pages: fixtures and an in-memory backend with the backend's rules. */

const NOW = '2026-12-22T12:00:00Z'
/** Far from the test's clock, so that "past" and "future" never depend on when the tests run. */
export const PAST = '2025-06-02T08:00:00Z'
export const FUTURE = '2099-03-04T09:30:00Z'
export const LATER = '2099-05-06T13:00:00Z'

export const MARIA = { id: 701, fullName: 'Maria Jensen' }
export const EMMA = { id: 702, fullName: 'Emma Clarke' }
export const DEVELOPER: EngineeringRoleReference = { id: 301, name: 'Senior Software Developer', seniorityLevelId: 161, defaultDurationMinutes: 90, active: true }

export const JONAS: Interviewer = { id: 41, firstName: 'Jonas', lastName: 'Berg', email: 'jonas.berg@example.com', available: true }
export const PRIYA: Interviewer = { id: 42, firstName: 'Priya', lastName: 'Nair', email: 'priya.nair@example.com', available: true }
export const SOFIA: Interviewer = { id: 43, firstName: 'Sofia', lastName: 'Marin', email: 'sofia.marin@example.com', available: false }

export const COMPLETED = 501
export const SCHEDULED = 502
export const CANCELLED = 503
export const IN_PROGRESS = 504
export const DRAFT = 505
export const READY = 506

function interview(overrides: Partial<Interview> & Pick<Interview, 'id'>): Interview {
  return {
    candidate: MARIA,
    candidateApplicationId: 801,
    engineeringRole: DEVELOPER,
    templateId: 601,
    templateName: 'Technical Screening',
    templateVersion: 3,
    scheduledAt: null,
    durationMinutes: 60,
    status: 'DRAFT',
    interviewers: [],
    competencies: [
      { competencyId: 193, name: 'Java and JVM', category: 'BACKEND', weight: 60, mandatory: true, minimumScore: 3 },
      { competencyId: 194, name: 'System Design', category: 'ARCHITECTURE', weight: 40, mandatory: false, minimumScore: null },
    ],
    questions: [
      {
        questionId: 241,
        questionVersionId: 242,
        questionVersionNumber: 2,
        competencyId: 193,
        title: 'Garbage collection',
        type: 'THEORETICAL',
        difficulty: 'ADVANCED',
        estimatedDurationMinutes: 10,
        allocatedDurationMinutes: 15,
      },
      {
        questionId: 251,
        questionVersionId: 252,
        questionVersionNumber: 1,
        competencyId: 194,
        title: 'Design a URL shortener',
        type: 'SYSTEM_DESIGN',
        difficulty: 'EXPERT',
        estimatedDurationMinutes: 30,
        allocatedDurationMinutes: null,
      },
    ],
    version: 0,
    createdAt: '2026-12-17T10:00:00Z',
    updatedAt: '2026-12-18T10:00:00Z',
    ...overrides,
  }
}

/** Like the development seed (014), with a draft that is ready to be scheduled. */
export function interviews(): Interview[] {
  return [
    interview({ id: COMPLETED, status: 'COMPLETED', scheduledAt: PAST, interviewers: [JONAS, PRIYA], version: 3 }),
    interview({
      id: SCHEDULED,
      status: 'SCHEDULED',
      templateId: 602,
      templateName: 'Senior Developer',
      templateVersion: 1,
      scheduledAt: LATER,
      durationMinutes: 90,
      interviewers: [JONAS, SOFIA],
      version: 1,
    }),
    interview({ id: CANCELLED, candidate: EMMA, candidateApplicationId: 811, status: 'CANCELLED', templateName: 'Senior Developer', version: 1 }),
    interview({ id: IN_PROGRESS, candidate: EMMA, candidateApplicationId: 811, status: 'IN_PROGRESS', scheduledAt: PAST, interviewers: [PRIYA], version: 2 }),
    interview({ id: DRAFT, candidate: EMMA, candidateApplicationId: 811, templateName: 'Senior Developer' }),
    interview({ id: READY, candidate: EMMA, candidateApplicationId: 811, scheduledAt: FUTURE, interviewers: [PRIYA] }),
  ]
}

const OPTIONS: InterviewerOption[] = [JONAS, PRIYA].map(({ id, firstName, lastName, email }) => ({ id, firstName, lastName, email }))
const PATH = /^\/api\/v1\/interviews(?:\/([^/]+))?(\/status)?$/

function summary({ templateVersion: _version, competencies: _competencies, questions: _questions, ...rest }: Interview): InterviewSummary {
  return rest
}

/**
 * An in-memory backend for interviews with the backend's rules for HR access, filters, order, versions and status
 * changes. `override` answers a request instead, when it returns a response.
 */
export function backend(roles: ApplicationRole[] = ['HR'], override: (request: RecordedRequest) => Response | undefined = () => undefined) {
  const stored = new Map(interviews().map((item) => [item.id, item]))
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (!roles.includes('HR')) {
      return problemResponse(403, 'Access denied.')
    }
    if (request.path === '/api/v1/interviews/interviewer-options') {
      return jsonResponse(200, OPTIONS)
    }
    const [, rawId, statusChange] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    if (id !== undefined && !Number.isSafeInteger(id)) {
      return problemResponse(400, 'Invalid request.', [{ field: 'id', message: 'must be a number' }])
    }
    const current = id === undefined ? undefined : stored.get(id)
    if (request.method === 'GET' && id === undefined) {
      return list(request.query)
    }
    if (!current) {
      return problemResponse(404, `Interview ${id} was not found.`)
    }
    if (request.method === 'GET') {
      return jsonResponse(200, current)
    }
    if (request.method === 'PATCH' && statusChange) {
      const body = request.body as { status: InterviewStatus; version: number }
      if (body.version !== current.version) {
        return staleVersionResponse()
      }
      if (body.status === current.status) {
        return jsonResponse(200, current)
      }
      if (!INTERVIEW_STATUS_CHANGES[current.status].includes(body.status)) {
        return problemResponse(409, `An interview cannot change from ${current.status} to ${body.status}.`)
      }
      // The backend's rules (`requireReadyToSchedule`), written out here so that the page's own check is tested
      if (body.status === 'SCHEDULED') {
        if (current.scheduledAt === null || Date.parse(current.scheduledAt) <= Date.now()) {
          return problemResponse(409, 'An interview needs a time in the future to be scheduled.')
        }
        if (current.interviewers.length === 0) {
          return problemResponse(409, 'An interview needs at least one interviewer to be scheduled.')
        }
        if (current.interviewers.some((interviewer) => !interviewer.available)) {
          return problemResponse(409, 'Every interviewer must be an active user with the INTERVIEWER role. Replace the interviewers who are not.')
        }
      }
      const updated = { ...current, status: body.status, version: current.version + 1, updatedAt: NOW }
      stored.set(current.id, updated)
      return jsonResponse(200, updated)
    }
    return problemResponse(405, 'Method not allowed.')
  })

  function list(query: URLSearchParams) {
    const status = query.get('status')
    const candidateId = query.get('candidateId')
    const interviewerUserId = query.get('interviewerUserId')
    const from = query.get('from')
    const to = query.get('to')
    if (from && to && Date.parse(to) <= Date.parse(from)) {
      return problemResponse(400, 'Invalid request.', [{ field: 'to', message: 'must be after from' }])
    }
    const descending = query.get('direction') === 'DESC'
    const time = (item: Interview) => (item.scheduledAt === null ? null : Date.parse(item.scheduledAt))
    const found = [...stored.values()]
      .filter((item) => !status || item.status === status)
      .filter((item) => !candidateId || String(item.candidate.id) === candidateId)
      .filter((item) => !interviewerUserId || item.interviewers.some((interviewer) => String(interviewer.id) === interviewerUserId))
      .filter((item) => !from || (time(item) ?? -Infinity) >= Date.parse(from))
      .filter((item) => !to || (time(item) ?? Infinity) < Date.parse(to))
      .sort((a, b) => {
        const [x, y] = [time(a), time(b)]
        // Without a time last in both directions, then by ID
        if (x === null || y === null) {
          return x === y ? a.id - b.id : x === null ? 1 : -1
        }
        return (descending ? y - x : x - y) || a.id - b.id
      })
      .map(summary)
    return jsonResponse(200, page(found))
  }

  const requests = (method: string) => stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  return { stored, requests, allRequests: stub.requests }
}
