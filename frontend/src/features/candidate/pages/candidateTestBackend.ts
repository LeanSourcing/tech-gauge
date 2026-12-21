import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import {
  APPLICATION_STATUS_CHANGES,
  isOpen,
  type ApplicationStatus,
  type Candidate,
  type CandidateSummary,
  type EngineeringRoleReference,
} from '../types'

/** Test support for the candidate pages: fixtures and an in-memory backend with the backend's rules. */

const NOW = '2026-12-21T12:00:00Z'

export const MARIA = 701
export const EMMA = 702
export const DEVELOPER: EngineeringRoleReference = { id: 301, name: 'Senior Software Developer', seniorityLevelId: 161, defaultDurationMinutes: 90, active: true }
export const ARCHITECT: EngineeringRoleReference = { id: 302, name: 'Software Architect', seniorityLevelId: 162, defaultDurationMinutes: 120, active: true }
export const RETIRED: EngineeringRoleReference = { id: 303, name: 'Retired role', seniorityLevelId: 161, defaultDurationMinutes: 60, active: false }
const ROLES = [DEVELOPER, ARCHITECT, RETIRED]
const PATH = /^\/api\/v1\/candidates(?:\/([^/]+))?(?:\/applications(?:\/([^/]+))?(\/status)?)?$/

export function maria(overrides: Partial<Candidate> = {}): Candidate {
  return {
    id: MARIA,
    fullName: 'Maria Jensen',
    email: 'maria.jensen@example.com',
    phone: '+45 20 12 34 56',
    profileReference: 'https://example.com/profiles/maria-jensen',
    internalNotes: 'Referred by an employee.\nPrefers interviews in the morning.',
    applications: [
      {
        id: 801,
        engineeringRole: DEVELOPER,
        recruitmentReference: 'REQ-2026-041',
        appliedOn: '2026-12-09',
        status: 'IN_PROCESS',
        createdAt: '2026-12-09T10:00:00Z',
        updatedAt: '2026-12-16T10:00:00Z',
      },
      {
        id: 802,
        engineeringRole: RETIRED,
        recruitmentReference: null,
        appliedOn: '2025-03-01',
        status: 'REJECTED',
        createdAt: '2025-03-01T10:00:00Z',
        updatedAt: '2025-03-20T10:00:00Z',
      },
    ],
    version: 2,
    createdAt: '2025-02-28T10:00:00Z',
    updatedAt: '2026-12-16T10:00:00Z',
    ...overrides,
  }
}

export function emma(): Candidate {
  return {
    id: EMMA,
    fullName: 'Emma Clarke',
    email: 'emma.clarke@example.com',
    phone: null,
    profileReference: null,
    internalNotes: null,
    applications: [],
    version: 0,
    createdAt: '2026-12-19T10:00:00Z',
    updatedAt: '2026-12-19T10:00:00Z',
  }
}

function summary(candidate: Candidate): CandidateSummary {
  const { id, fullName, email, version, createdAt, updatedAt } = candidate
  const applications = candidate.applications.map(({ id: applicationId, engineeringRole, status }) => ({ id: applicationId, engineeringRole, status }))
  return { id, fullName, email, applications, version, createdAt, updatedAt }
}

/**
 * An in-memory backend for candidates with the backend's rules for HR access, versions and unique emails.
 * `override` answers a request instead, when it returns a response.
 */
export function backend(roles: ApplicationRole[] = ['HR'], override: (request: RecordedRequest) => Response | undefined = () => undefined) {
  const candidates = new Map<number, Candidate>([
    [MARIA, maria()],
    [EMMA, emma()],
  ])
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/engineering-roles') {
      const active = request.query.get('active')
      const roles = [RETIRED, DEVELOPER, ARCHITECT].filter((role) => active === null || String(role.active) === active)
      return jsonResponse(200, page(roles.sort((a, b) => a.name.localeCompare(b.name))))
    }
    if (!roles.includes('HR')) {
      return problemResponse(403, 'Access denied.')
    }
    const [, rawId, rawApplicationId, status] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    const body = request.body as Record<string, unknown>
    const current = id ? candidates.get(id) : undefined
    if (request.method === 'GET') {
      if (id) {
        return current ? jsonResponse(200, current) : problemResponse(404, 'Candidate 404 was not found.')
      }
      const { query } = request
      const search = query.get('search')?.toLowerCase()
      const roleId = query.get('engineeringRoleId')
      const status = query.get('applicationStatus')
      const found = [...candidates.values()]
        .filter((item) => !search || item.fullName.toLowerCase().includes(search) || item.email.includes(search))
        .filter(
          (item) =>
            (!roleId && !status) ||
            item.applications.some(
              (application) => (!roleId || String(application.engineeringRole.id) === roleId) && (!status || application.status === status),
            ),
        )
        .sort((a, b) => a.fullName.localeCompare(b.fullName))
        .map(summary)
      return jsonResponse(200, page(found))
    }
    if (request.path.includes('/applications')) {
      return applications(current, rawApplicationId === undefined ? undefined : Number(rawApplicationId), status !== undefined, request)
    }
    const email = String(body.email).toLowerCase()
    if ([...candidates.values()].some((item) => item.email === email && item.id !== id)) {
      return problemResponse(409, 'A candidate with this email already exists.')
    }
    const fields = {
      fullName: String(body.fullName),
      email,
      phone: (body.phone as string | null) ?? null,
      profileReference: (body.profileReference as string | null) ?? null,
      internalNotes: (body.internalNotes as string | null) ?? null,
    }
    if (request.method === 'POST') {
      const created: Candidate = { ...emma(), ...fields, id: 999 }
      candidates.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!current) {
      return problemResponse(404, 'Candidate 404 was not found.')
    }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    const updated = { ...current, ...fields, version: current.version + 1 }
    candidates.set(current.id, updated)
    return jsonResponse(200, updated)
  })
  /** The application endpoints, with the backend's rules: one open application per role, transitions, closed ones. */
  function applications(current: Candidate | undefined, applicationId: number | undefined, statusChange: boolean, request: RecordedRequest) {
    const body = request.body as Record<string, unknown>
    if (!current) {
      return problemResponse(404, 'Candidate 404 was not found.')
    }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    const existing = current.applications.find((application) => application.id === applicationId)
    if (applicationId !== undefined && !existing) {
      return problemResponse(404, `Candidate application ${applicationId} was not found.`)
    }
    let list = current.applications
    if (statusChange && existing) {
      const target = body.status as ApplicationStatus
      if (target !== existing.status && !APPLICATION_STATUS_CHANGES[existing.status].includes(target)) {
        return problemResponse(409, `An application cannot change from ${existing.status} to ${target}.`)
      }
      list = list.map((application) => (application === existing ? { ...application, status: target, updatedAt: NOW } : application))
    } else {
      const role = ROLES.find((item) => item.id === body.engineeringRoleId)
      if (!role) {
        return problemResponse(400, 'Invalid request.', [{ field: 'engineeringRoleId', message: 'does not refer to an existing engineering role' }])
      }
      if (existing && !isOpen(existing.status)) {
        return problemResponse(409, 'A closed application cannot be changed.')
      }
      if (existing && existing.status !== 'NEW' && role.id !== existing.engineeringRole.id) {
        return problemResponse(409, 'The role of an application can change only while it is new.')
      }
      if ((!existing || role.id !== existing.engineeringRole.id) && !role.active) {
        return problemResponse(400, 'Invalid request.', [{ field: 'engineeringRoleId', message: 'refers to an inactive engineering role' }])
      }
      if (list.some((application) => application !== existing && application.engineeringRole.id === role.id && isOpen(application.status))) {
        return problemResponse(409, `The candidate already has an open application for ${role.name}.`)
      }
      const reference = (body.recruitmentReference as string | null) ?? ''
      const appliedOn = String(body.appliedOn)
      const tomorrow = new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString().slice(0, 10)
      const invalid = [
        ...(reference.length > 100 ? [{ field: 'recruitmentReference', message: 'size must be between 0 and 100' }] : []),
        ...(appliedOn < '2000-01-01' ? [{ field: 'appliedOn', message: 'must not be before 2000-01-01' }] : []),
        ...(appliedOn > tomorrow ? [{ field: 'appliedOn', message: 'must not be in the future' }] : []),
      ]
      if (invalid.length > 0) {
        return problemResponse(400, 'Invalid request.', invalid)
      }
      const fields = {
        engineeringRole: role,
        recruitmentReference: (body.recruitmentReference as string | null) ?? null,
        appliedOn: String(body.appliedOn),
        updatedAt: NOW,
      }
      list = existing
        ? list.map((application) => (application === existing ? { ...application, ...fields } : application))
        : [...list, { id: 900 + list.length, status: 'NEW', createdAt: NOW, ...fields }]
    }
    const sorted = [...list].sort((a, b) => b.appliedOn.localeCompare(a.appliedOn) || b.id - a.id)
    const updated = { ...current, applications: sorted, version: current.version + 1, updatedAt: NOW }
    candidates.set(current.id, updated)
    return jsonResponse(200, updated)
  }

  const requests = (method: string) => stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  return { candidates, requests }
}
