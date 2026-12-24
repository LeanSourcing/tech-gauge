import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import {
  INTERVIEW_STATUS_CHANGES,
  type EngineeringRoleReference,
  type Interview,
  type HiringManager,
  type Interviewer,
  type InterviewerOption,
  type CandidateForInterview,
  type InterviewStatus,
  type InterviewSummary,
  type TemplateOption,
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
    hiringManagers: [],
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
    interview({ id: COMPLETED, status: 'COMPLETED', scheduledAt: PAST, interviewers: [JONAS, PRIYA], hiringManagers: [HANA], version: 3 }),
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

export const ANA: Interviewer = { id: 44, firstName: 'Ana', lastName: 'Costa', email: 'ana.costa@example.com', available: true }
export const BEN: Interviewer = { id: 45, firstName: 'Ben', lastName: 'Okafor', email: 'ben.okafor@example.com', available: true }
export const CHEN: Interviewer = { id: 46, firstName: 'Chen', lastName: 'Wei', email: 'chen.wei@example.com', available: true }
export const DANA: Interviewer = { id: 47, firstName: 'Dana', lastName: 'Levi', email: 'dana.levi@example.com', available: true }
/** Six available interviewers, so that the limit of five can be passed; Sofia Marin is not available. */
const AVAILABLE = [JONAS, PRIYA, ANA, BEN, CHEN, DANA]
const OPTIONS: InterviewerOption[] = AVAILABLE.map(({ id, firstName, lastName, email }) => ({ id, firstName, lastName, email }))
const USERS = [...AVAILABLE, SOFIA]

export const HANA: HiringManager = { id: 61, firstName: 'Hana', lastName: 'Lee', email: 'hana.lee@example.com', available: true }
export const OTTO: HiringManager = { id: 62, firstName: 'Otto', lastName: 'Brandt', email: 'otto.brandt@example.com', available: true }
export const RITA: HiringManager = { id: 63, firstName: 'Rita', lastName: 'Moreno', email: 'rita.moreno@example.com', available: false }
/** Six available hiring managers, so that the limit of five can be passed; Rita Moreno is not available. */
const AVAILABLE_MANAGERS: HiringManager[] = [
  HANA,
  OTTO,
  { id: 64, firstName: 'Lena', lastName: 'Fischer', email: 'lena.fischer@example.com', available: true },
  { id: 65, firstName: 'Max', lastName: 'Keller', email: 'max.keller@example.com', available: true },
  { id: 66, firstName: 'Nora', lastName: 'Quinn', email: 'nora.quinn@example.com', available: true },
  { id: 67, firstName: 'Paul', lastName: 'Young', email: 'paul.young@example.com', available: true },
]
const MANAGER_OPTIONS: InterviewerOption[] = AVAILABLE_MANAGERS.map(({ id, firstName, lastName, email }) => ({ id, firstName, lastName, email }))
const MANAGERS = [...AVAILABLE_MANAGERS, RITA]
const PATH = /^\/api\/v1\/interviews(?:\/([^/]+))?(\/status|\/interviewers|\/hiring-managers)?$/

/** Applications of the candidates, for the schedule form: one per status that matters. */
export const IN_PROCESS_APPLICATION = 801
export const ON_HOLD_APPLICATION = 802
export const NEW_APPLICATION = 811
export const TEMPLATES: TemplateOption[] = [
  { id: 602, name: 'Senior Developer', durationMinutes: 90, version: 1 },
  { id: 601, name: 'Technical Screening', durationMinutes: 60, version: 3 },
]

export function candidates(): CandidateForInterview[] {
  return [
    {
      id: MARIA.id,
      fullName: MARIA.fullName,
      applications: [
        { id: IN_PROCESS_APPLICATION, engineeringRole: DEVELOPER, status: 'IN_PROCESS' },
        { id: ON_HOLD_APPLICATION, engineeringRole: { id: 302, name: 'Software Architect', active: true }, status: 'ON_HOLD' },
      ],
    },
    { id: EMMA.id, fullName: EMMA.fullName, applications: [{ id: NEW_APPLICATION, engineeringRole: DEVELOPER, status: 'NEW' }] },
  ]
}

type Violation = { field: string; message: string }

/** `InterviewService.requireAssignable`: each user once; new ones available; those already assigned kept. */
function assignable(
  ids: number[],
  alreadyAssigned: readonly number[],
  field = 'interviewerIds',
  users: readonly Interviewer[] = USERS,
  role = 'INTERVIEWER',
): Violation[] {
  if (ids.length > 5) {
    return [{ field, message: 'size must be between 0 and 5' }]
  }
  if (new Set(ids).size !== ids.length) {
    return [{ field, message: 'must not contain the same user twice' }]
  }
  return ids.flatMap((userId, index) => {
    const user = users.find((item) => item.id === userId)
    if (!user) {
      return [{ field: `${field}[${index}]`, message: 'does not refer to an existing user' }]
    }
    return !alreadyAssigned.includes(userId) && !user.available
      ? [{ field: `${field}[${index}]`, message: `must refer to an active user with the ${role} role` }]
      : []
  })
}

/** `InterviewService.requireFuture` and the duration limits of `InterviewRules`. */
function timing(scheduledAt: string | null, unchanged: string | null, durationMinutes: number): Violation[] {
  return [
    ...(scheduledAt !== null && scheduledAt !== unchanged && Date.parse(scheduledAt) <= Date.now()
      ? [{ field: 'scheduledAt', message: 'must be in the future' }]
      : []),
    ...(!Number.isInteger(durationMinutes) || durationMinutes < 15 || durationMinutes > 480
      ? [{ field: 'durationMinutes', message: 'must be between 15 and 480' }]
      : []),
  ]
}

function invalid(violations: Violation[]): Response | undefined {
  return violations.length > 0 ? problemResponse(400, 'Invalid request.', violations) : undefined
}

function summary({
  templateVersion: _version,
  hiringManagers: _hiringManagers,
  competencies: _competencies,
  questions: _questions,
  ...rest
}: Interview): InterviewSummary {
  return rest
}

/**
 * An in-memory backend for interviews with the backend's rules for HR access, filters, order, versions and status
 * changes. `override` answers a request instead, when it returns a response.
 */
export function backend(
  roles: ApplicationRole[] = ['HR'],
  // A promise answers later, to test what is shown while a request runs
  override: (request: RecordedRequest) => Response | Promise<Response> | undefined = () => undefined,
) {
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
    if (request.path === '/api/v1/interviews/hiring-manager-options') {
      return jsonResponse(200, MANAGER_OPTIONS)
    }
    const candidatePath = /^\/api\/v1\/candidates\/(\d+)$/.exec(request.path)
    if (candidatePath) {
      const found = candidates().find((item) => item.id === Number(candidatePath[1]))
      return found ? jsonResponse(200, found) : problemResponse(404, `Candidate ${candidatePath[1]} was not found.`)
    }
    if (request.path === '/api/v1/interviews/template-options') {
      const applicationId = Number(request.query.get('applicationId'))
      const application = candidates().flatMap((item) => item.applications).find((item) => item.id === applicationId)
      return application ? jsonResponse(200, application.engineeringRole.id === DEVELOPER.id ? TEMPLATES : []) : problemResponse(400, 'Invalid request.')
    }
    if (request.method === 'POST' && request.path === '/api/v1/interviews') {
      return create(request.body as Record<string, unknown>)
    }
    const [, rawId, subpath] = PATH.exec(request.path) ?? []
    const statusChange = subpath === '/status'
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
    if (request.method === 'PUT' && subpath === '/hiring-managers') {
      // `InterviewService.replaceHiringManagers`: any status but cancelled
      const body = request.body as { hiringManagerIds: number[]; version: number }
      if (body.version !== current.version) {
        return staleVersionResponse()
      }
      if (current.status === 'CANCELLED') {
        return problemResponse(409, 'The hiring managers of a cancelled interview cannot be changed.')
      }
      const ids = body.hiringManagerIds
      const refused = invalid(assignable(ids, current.hiringManagers.map((manager) => manager.id), 'hiringManagerIds', MANAGERS, 'HIRING_MANAGER'))
      if (refused) {
        return refused
      }
      const hiringManagers = ids.map((userId) => MANAGERS.find((user) => user.id === userId) as HiringManager).sort((a, b) => a.lastName.localeCompare(b.lastName))
      const unchanged = JSON.stringify(hiringManagers) === JSON.stringify(current.hiringManagers)
      const updated = unchanged ? current : { ...current, hiringManagers, version: current.version + 1, updatedAt: NOW }
      stored.set(current.id, updated)
      return jsonResponse(200, updated)
    }
    if (request.method === 'PUT') {
      const body = request.body as { scheduledAt?: string | null; durationMinutes?: number; interviewerIds?: number[]; version: number }
      if (body.version !== current.version) {
        return staleVersionResponse()
      }
      if (current.status !== 'DRAFT' && current.status !== 'SCHEDULED') {
        return problemResponse(409, 'Only draft and scheduled interviews can be changed.')
      }
      const scheduled = current.status === 'SCHEDULED'
      let updated: Interview
      if (subpath === '/interviewers') {
        const ids = body.interviewerIds ?? []
        const refused =
          invalid(scheduled && ids.length === 0 ? [{ field: 'interviewerIds', message: 'must not be empty for a scheduled interview' }] : []) ??
          invalid(assignable(ids, current.interviewers.map((interviewer) => interviewer.id)))
        if (refused) {
          return refused
        }
        // The backend lists the interviewers by last name
        const interviewers = ids.map((userId) => USERS.find((user) => user.id === userId) as Interviewer).sort((a, b) => a.lastName.localeCompare(b.lastName))
        updated = { ...current, interviewers }
      } else {
        const scheduledAt = body.scheduledAt ?? null
        const refused =
          invalid(scheduled && scheduledAt === null ? [{ field: 'scheduledAt', message: 'is required for a scheduled interview' }] : []) ??
          invalid(timing(scheduledAt, current.scheduledAt, body.durationMinutes ?? 0))
        if (refused) {
          return refused
        }
        updated = { ...current, scheduledAt, durationMinutes: body.durationMinutes ?? current.durationMinutes }
      }
      updated = { ...updated, version: current.version + 1, updatedAt: NOW }
      stored.set(current.id, updated)
      return jsonResponse(200, updated)
    }
    return problemResponse(405, 'Method not allowed.')
  })

  /** `InterviewService.create`: an open application, an active template of its role, a draft with the template's copy. */
  function create(body: Record<string, unknown>) {
    const applicationId = body.candidateApplicationId as number
    const candidate = candidates().find((item) => item.applications.some((application) => application.id === applicationId))
    const application = candidate?.applications.find((item) => item.id === applicationId)
    if (!candidate || !application) {
      return problemResponse(400, 'Invalid request.', [{ field: 'candidateApplicationId', message: 'does not refer to an existing application' }])
    }
    if (application.status !== 'NEW' && application.status !== 'IN_PROCESS') {
      return problemResponse(409, 'The application is on hold or closed. Interviews are only for applications that are new or in process.')
    }
    const template = TEMPLATES.find((item) => item.id === body.interviewTemplateId)
    if (!template || application.engineeringRole.id !== DEVELOPER.id) {
      return problemResponse(400, 'Invalid request.', [{ field: 'interviewTemplateId', message: 'refers to a template that is not active' }])
    }
    const ids = (body.interviewerIds as number[] | undefined) ?? []
    const scheduledAt = (body.scheduledAt as string | null | undefined) ?? null
    const duration = (body.durationMinutes as number | undefined) ?? template.durationMinutes
    const refused = invalid(assignable(ids, [])) ?? invalid(timing(scheduledAt, null, duration))
    if (refused) {
      return refused
    }
    const created = interview({
      id: 900 + stored.size,
      candidate: { id: candidate.id, fullName: candidate.fullName },
      candidateApplicationId: applicationId,
      templateId: template.id,
      templateName: template.name,
      templateVersion: template.version,
      scheduledAt,
      durationMinutes: duration,
      interviewers: ids.map((userId) => USERS.find((user) => user.id === userId) as Interviewer).sort((a, b) => a.lastName.localeCompare(b.lastName)),
      createdAt: NOW,
      updatedAt: NOW,
    })
    stored.set(created.id, created)
    return jsonResponse(201, created)
  }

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
