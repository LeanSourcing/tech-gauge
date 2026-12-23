import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import type { AssignedInterview, InterviewStatus, InterviewWorkspace, WorkspaceQuestion } from '../types'

/** Test support for the interviewer pages: workspaces and an in-memory backend with the backend's rules (I11, I12). */

/** The logged-in user of `tokens()` (`currentUser`), assigned to most interviews below. */
const ME = { id: 1, firstName: 'Ada', lastName: 'Lovelace' }
const JONAS = { id: 41, firstName: 'Jonas', lastName: 'Berg' }
const ROLE = { id: 301, name: 'Senior Software Developer', seniorityLevelId: 161, defaultDurationMinutes: 90, active: true }

export const UPCOMING = 8001
export const STARTED = 8002
export const DONE = 8003
export const DRAFTED = 8004
export const DROPPED = 8005
export const OTHERS = 8006

const SYSTEM_DESIGN_QUESTION: WorkspaceQuestion = {
  questionId: 251,
  questionVersionId: 252,
  questionVersionNumber: 1,
  competencyId: 194,
  title: 'Design a URL shortener',
  type: 'SYSTEM_DESIGN',
  difficulty: 'EXPERT',
  estimatedDurationMinutes: 30,
  allocatedDurationMinutes: 25,
  questionText: 'Design a service that shortens URLs.\nIt handles 10,000 writes a second.',
  expectedAnswer: 'Hashing or a counter, a key-value store, caching of hot keys.',
  rubric: ['No design.', 'A single server.', 'Storage and hashing.', 'Scaling and caching.', 'Trade-offs explained.'],
  practicalScenario: 'Traffic doubles on Black Friday.',
  followUpQuestions: ['How do you expire links?', 'How do you count clicks?'],
}

const GC_QUESTION: WorkspaceQuestion = {
  questionId: 241,
  questionVersionId: 242,
  questionVersionNumber: 2,
  competencyId: 193,
  title: 'Garbage collection',
  type: 'THEORETICAL',
  difficulty: 'ADVANCED',
  estimatedDurationMinutes: 10,
  allocatedDurationMinutes: null,
  questionText: 'How does G1 decide what to collect?',
  expectedAnswer: 'Regions with the most garbage first.',
  rubric: ['No idea.', 'Knows GC exists.', 'Knows generations.', 'Knows regions.', 'Explains trade-offs.'],
  practicalScenario: null,
  followUpQuestions: [],
}

const STREAMS_QUESTION: WorkspaceQuestion = { ...GC_QUESTION, questionId: 243, questionVersionId: 244, title: 'Streams', questionText: 'When is a parallel stream slower?' }

export function workspace(overrides: Partial<InterviewWorkspace> & Pick<InterviewWorkspace, 'id'>): InterviewWorkspace {
  return {
    candidate: { id: 701, fullName: 'Maria Jensen' },
    engineeringRole: ROLE,
    templateName: 'Senior Developer',
    templateVersion: 1,
    scheduledAt: '2099-05-06T13:00:00Z',
    durationMinutes: 90,
    status: 'SCHEDULED',
    interviewers: [JONAS, ME],
    competencies: [
      { competencyId: 193, name: 'Java and JVM', category: 'BACKEND', weight: 50, mandatory: true, minimumScore: 3 },
      { competencyId: 194, name: 'System Design', category: 'ARCHITECTURE', weight: 30, mandatory: false, minimumScore: null },
      { competencyId: 195, name: 'Leadership', category: 'LEADERSHIP', weight: 20, mandatory: true, minimumScore: null },
    ],
    // Interview order: the System Design question first, then the two Java questions
    questions: [SYSTEM_DESIGN_QUESTION, GC_QUESTION, STREAMS_QUESTION],
    ...overrides,
  }
}

/**
 * Every interview of the backend, with the statuses interviewers must not see and one not assigned to the user. The
 * draft and the cancelled interview are cast: the backend never sends them to interviewers, which is what is tested.
 */
export function workspaces(): InterviewWorkspace[] {
  return [
    workspace({ id: UPCOMING }),
    workspace({ id: STARTED, candidate: { id: 702, fullName: 'Emma Clarke' }, templateName: 'Technical Screening', status: 'IN_PROGRESS', scheduledAt: '2026-12-22T08:30:00Z', durationMinutes: 60, interviewers: [ME] }),
    workspace({ id: DONE, status: 'COMPLETED', templateName: 'Technical Screening', scheduledAt: '2026-12-18T09:00:00Z' }),
    workspace({ id: DRAFTED, status: 'DRAFT' as InterviewWorkspace['status'] }),
    workspace({ id: DROPPED, status: 'CANCELLED' as InterviewWorkspace['status'] }),
    workspace({ id: OTHERS, interviewers: [JONAS] }),
  ]
}

const VISIBLE: readonly InterviewStatus[] = ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED']
const PATH = /^\/api\/v1\/interviews\/(?:assigned-to-me|([^/]+)\/workspace)$/

function summary({ templateVersion: _version, competencies: _competencies, questions: _questions, ...rest }: InterviewWorkspace): AssignedInterview {
  return rest
}

/**
 * An in-memory backend for the interviewer endpoints: INTERVIEWER only (403 otherwise), assigned and visible
 * interviews only (404 otherwise, as for an unknown ID). `override` answers a request instead, when it returns one.
 */
export function backend(
  roles: ApplicationRole[] = ['INTERVIEWER'],
  // A promise answers later, to test what is shown while a request runs
  override: (request: RecordedRequest) => Response | Promise<Response> | undefined = () => undefined,
) {
  const stored = new Map(workspaces().map((item) => [item.id, item]))
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (!roles.includes('INTERVIEWER')) {
      return problemResponse(403, 'Access denied.')
    }
    const visible = (item: InterviewWorkspace) => item.interviewers.some((interviewer) => interviewer.id === ME.id) && VISIBLE.includes(item.status)
    const match = PATH.exec(request.path)
    if (!match) {
      return problemResponse(404, 'Not found.')
    }
    if (match[1] !== undefined) {
      const found = stored.get(Number(match[1]))
      return found && visible(found) ? jsonResponse(200, found) : problemResponse(404, `Interview ${match[1]} was not found.`)
    }
    const status = request.query.get('status')
    if (status !== null && !VISIBLE.includes(status as InterviewStatus)) {
      return problemResponse(400, 'Invalid request.', [{ field: 'status', message: 'must be one of [COMPLETED, IN_PROGRESS, SCHEDULED]' }])
    }
    const descending = request.query.get('direction') === 'DESC'
    const found = [...stored.values()]
      .filter(visible)
      .filter((item) => status === null || item.status === status)
      .sort((a, b) => (descending ? -1 : 1) * (Date.parse(a.scheduledAt) - Date.parse(b.scheduledAt)) || a.id - b.id)
      .map(summary)
    return jsonResponse(200, page(found))
  })
  const requests = () => stub.requests.filter((request) => request.path.startsWith('/api/v1/interviews'))
  return { stored, requests }
}
