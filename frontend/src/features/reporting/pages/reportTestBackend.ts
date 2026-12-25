import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { tokens } from '../../../test/fixtures'
import type { HiringDecision, InterviewReport, ReportEvaluation, ReportSummary } from '../types'

/** Test support for the report pages: a report like the seeded completed interview, and the backend's access rules. */

export const COMPLETED = 501
export const PROVISIONAL = 502
export const UNSUBMITTED = 503
export const RUNNING = 504
export const OTHERS = 505
/** Completed, assigned, and already decided by another hiring manager. */
export const DECIDED = 506

const JAVA = 193
const SPRING = 196
const DATABASE = 197
const BERG = { id: 41, firstName: 'Jonas', lastName: 'Berg' }
const MARIN = { id: 43, firstName: 'Sofia', lastName: 'Marin' }

function evaluation(id: number, interviewer: typeof BERG, overrides: Partial<ReportEvaluation>): ReportEvaluation {
  return {
    id,
    interviewer,
    recommendation: 'YES',
    generalFeedback: 'Feedback.',
    strengths: null,
    weaknesses: null,
    scores: [],
    questions: [],
    overallScore: 3,
    submittedAt: '2026-12-18T12:30:00Z',
    ...overrides,
  }
}

/** The seeded completed interview's results (changeset 016), as HR's view tests have them, with question scores. */
export function report(interviewId = COMPLETED): InterviewReport {
  return {
    interviewId,
    candidate: { id: 701, fullName: 'Maria Jensen' },
    engineeringRole: { id: 301, name: 'Senior Software Developer', seniorityLevel: 'Senior' },
    templateName: 'Technical Screening',
    templateVersion: 3,
    scheduledAt: '2026-12-18T09:00:00Z',
    durationMinutes: 90,
    complete: true,
    interviewers: [
      { ...BERG, progress: 'SUBMITTED', submittedAt: '2026-12-19T09:30:00Z' },
      { ...MARIN, progress: 'SUBMITTED', submittedAt: '2026-12-18T12:30:00Z' },
    ],
    competencies: [
      { competencyId: JAVA, name: 'Java and JVM', weight: 40, mandatory: true, minimumScore: 3, scores: [{ interviewerId: 41, score: 3 }, { interviewerId: 43, score: 5 }], combinedScore: 4, interviewersDisagree: true, thresholdMet: true, interviewersBelowMinimum: [] },
      { competencyId: SPRING, name: 'Spring Framework', weight: 35, mandatory: true, minimumScore: 3, scores: [{ interviewerId: 41, score: 2 }, { interviewerId: 43, score: 3 }], combinedScore: 2.5, interviewersDisagree: false, thresholdMet: false, interviewersBelowMinimum: [41] },
      { competencyId: DATABASE, name: 'Database Design', weight: 25, mandatory: false, minimumScore: null, scores: [{ interviewerId: 41, score: 4 }, { interviewerId: 43, score: 4 }], combinedScore: 4, interviewersDisagree: false, thresholdMet: null, interviewersBelowMinimum: [] },
    ],
    overallScore: 3.48,
    mandatoryThresholdsMet: false,
    evaluations: [
      evaluation(11, BERG, {
        recommendation: 'NO',
        generalFeedback: 'Solid Java basics, but Spring knowledge is below the level needed.',
        weaknesses: 'Transactions and Spring Boot configuration.',
        scores: [
          { competencyId: JAVA, score: 3, evidence: 'Knew the basics of garbage collection.' },
          { competencyId: SPRING, score: 2, evidence: 'Could not explain transaction propagation.' },
          { competencyId: DATABASE, score: 4, evidence: 'Good indexing strategy.' },
        ],
        questions: [
          { questionId: 241, number: 1, title: 'Garbage collection', score: 3, notAsked: false },
          { questionId: 243, number: 2, title: 'Transaction propagation', score: null, notAsked: true },
          { questionId: 245, number: 3, title: 'Indexing a large table', score: null, notAsked: false },
        ],
        overallScore: 2.9,
        submittedAt: '2026-12-19T09:30:00Z',
      }),
      evaluation(10, MARIN, {
        generalFeedback: 'Strong Java background.',
        strengths: 'Clear explanations.',
        scores: [
          { competencyId: JAVA, score: 5, evidence: 'Explained G1 regions.' },
          { competencyId: SPRING, score: 3, evidence: 'Knew dependency injection well.' },
          { competencyId: DATABASE, score: 4, evidence: null },
        ],
        questions: [
          { questionId: 241, number: 1, title: 'Garbage collection', score: null, notAsked: false },
          { questionId: 243, number: 2, title: 'Transaction propagation', score: null, notAsked: false },
          { questionId: 245, number: 3, title: 'Indexing a large table', score: null, notAsked: false },
        ],
        overallScore: 4.05,
      }),
    ],
    hiringDecision: null,
    canRecordDecision: false,
  }
}

/** A decision recorded by another hiring manager, with a reason over two lines. */
export function decision(overrides: Partial<HiringDecision> = {}): HiringDecision {
  return {
    decision: 'NO_HIRE',
    reason: 'Spring knowledge below the level needed.\nThe mandatory threshold is not met.',
    decidedBy: { id: 52, firstName: 'Otto', lastName: 'Brandt' },
    decidedAt: '2026-12-21T14:05:00Z',
    ...overrides,
  }
}

function reports(): Map<number, InterviewReport> {
  const provisional = report(PROVISIONAL)
  const unsubmitted = report(UNSUBMITTED)
  return new Map([
    [COMPLETED, report()],
    [
      PROVISIONAL,
      {
        ...provisional,
        complete: false,
        interviewers: [provisional.interviewers[0], { ...MARIN, progress: 'IN_PROGRESS', submittedAt: null }],
        evaluations: [provisional.evaluations[0]],
      },
    ],
    [
      UNSUBMITTED,
      {
        ...unsubmitted,
        complete: false,
        interviewers: [{ ...BERG, progress: 'NOT_STARTED', submittedAt: null }],
        evaluations: [],
        overallScore: null,
        mandatoryThresholdsMet: null,
      },
    ],
    [OTHERS, report(OTHERS)],
    [DECIDED, { ...report(DECIDED), hiringDecision: decision() }],
  ])
}

/** The hiring manager's assignments: every report but `OTHERS`, and the interview that is still running. */
const ASSIGNED = [COMPLETED, PROVISIONAL, UNSUBMITTED, RUNNING, DECIDED]

/** `count` reports for the list, a day apart, the newest first. */
export function summaries(count = 3): ReportSummary[] {
  return Array.from({ length: count }, (_, index) => ({
    interviewId: 600 + index,
    candidate: { id: 700 + index, fullName: `Candidate ${index + 1}` },
    engineeringRole: { id: 301, name: 'Senior Software Developer', seniorityLevel: 'Senior' },
    templateName: 'Technical Screening',
    scheduledAt: new Date(Date.UTC(2026, 11, 20 - index, 9)).toISOString(),
    interviewers: 2,
    submittedEvaluations: index === 0 ? 1 : 2,
    hiringDecision: index === 0 ? null : index === 1 ? 'HIRE' : 'NO_HIRE',
  }))
}

/**
 * An in-memory backend with `ReportService`'s rules: HR reads any report, a hiring manager those they are assigned
 * to and gets 404 for the others, also before completion; an interview that is not completed gives 409. Only hiring
 * managers have a list, newest first unless `direction=ASC`, in pages of 20. With `HiringDecisionService`'s rules, an
 * assigned hiring manager records the decision of a completed interview once, as the logged-in Ada Lovelace.
 */
export function reportBackend(
  roles: ApplicationRole[] = ['HIRING_MANAGER'],
  list: ReportSummary[] = summaries(),
  // Answers a request instead, when it returns a response
  override: (request: RecordedRequest) => Response | Promise<Response> | undefined = () => undefined,
) {
  const stored = reports()
  return stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    const hr = roles.includes('HR')
    const reportPath = /^\/api\/v1\/interviews\/(\d+)\/report$/.exec(request.path)
    if (reportPath) {
      const id = Number(reportPath[1])
      if (!hr && !roles.includes('HIRING_MANAGER')) {
        return problemResponse(403, 'Access denied.')
      }
      const known = stored.has(id) || id === RUNNING
      if (!known || (!hr && !ASSIGNED.includes(id))) {
        return problemResponse(404, `Interview ${id} was not found.`)
      }
      const found = stored.get(id)
      return found
        ? jsonResponse(200, { ...found, canRecordDecision: roles.includes('HIRING_MANAGER') && ASSIGNED.includes(id) && !found.hiringDecision })
        : problemResponse(409, 'The report is available once the interview is completed.')
    }
    const decisionPath = /^\/api\/v1\/interviews\/(\d+)\/hiring-decision$/.exec(request.path)
    if (decisionPath && request.method === 'POST') {
      const id = Number(decisionPath[1])
      if (!roles.includes('HIRING_MANAGER')) {
        return problemResponse(403, 'Access denied.')
      }
      if (!ASSIGNED.includes(id)) {
        return problemResponse(404, `Interview ${id} was not found.`)
      }
      const found = stored.get(id)
      if (!found) {
        return problemResponse(409, 'A hiring decision can be recorded once the interview is completed.')
      }
      if (found.hiringDecision) {
        return problemResponse(409, 'A hiring decision has already been recorded for this interview.')
      }
      const body = request.body as { decision?: string; reason?: string }
      const errors = [
        ...(body.decision === 'HIRE' || body.decision === 'NO_HIRE' ? [] : [{ field: 'decision', message: 'must not be null' }]),
        ...(body.reason?.trim() ? [] : [{ field: 'reason', message: 'must contain visible characters' }]),
      ]
      if (errors.length > 0) {
        return problemResponse(400, 'The request is invalid.', errors)
      }
      const recorded: HiringDecision = {
        decision: body.decision as HiringDecision['decision'],
        reason: (body.reason ?? '').trim(),
        decidedBy: { id: 1, firstName: 'Ada', lastName: 'Lovelace' },
        decidedAt: '2026-12-24T15:20:00Z',
      }
      stored.set(id, { ...found, hiringDecision: recorded })
      return jsonResponse(201, recorded)
    }
    if (request.path === '/api/v1/reports') {
      if (!roles.includes('HIRING_MANAGER')) {
        return problemResponse(403, 'Access denied.')
      }
      const ordered = request.query.get('direction') === 'ASC' ? [...list].reverse() : list
      const pageNumber = Number(request.query.get('page') ?? '0')
      const size = Number(request.query.get('size') ?? '20')
      return jsonResponse(200, {
        content: ordered.slice(pageNumber * size, (pageNumber + 1) * size),
        page: pageNumber,
        size,
        totalElements: ordered.length,
        totalPages: Math.max(1, Math.ceil(ordered.length / size)),
      })
    }
    return problemResponse(404, 'Not found.')
  })
}
