import type { ApplicationRole } from '../../auth/types'
import { backend as workspaceBackend } from '../../interview/pages/workspaceTestBackend'
import type { InterviewWorkspace } from '../../interview/types'
import { jsonResponse, problemResponse, staleVersionResponse, type RecordedRequest } from '../../../test/fetchStub'
import { LIMITS, type Evaluation, type UpdateEvaluationRequest } from '../types'

/**
 * An in-memory backend for the interviewer's own evaluations with the backend's rules (E2, E3, E5), on top of the
 * workspace test backend: the logged-in user's evaluations only, of assigned and visible interviews (404 otherwise),
 * started only once the interview is in progress or completed, saved whole with the version, final once submitted.
 * The score of a competency with questions is the mean of its scored questions, with two decimals (D1-D3).
 */

const ME = 1
const VISIBLE = ['SCHEDULED', 'IN_PROGRESS', 'COMPLETED']
const MINE = /^\/api\/v1\/interviews\/(\d+)\/evaluations(\/mine)?$/
const ONE = /^\/api\/v1\/evaluations\/(\d+)(\/submit)?$/
const NOW = '2026-12-22T10:00:00Z'

/** A draft of the interview with nothing entered yet, as the backend starts it. */
export function emptyEvaluation(workspace: InterviewWorkspace, id = 9001): Evaluation {
  return {
    id,
    interviewId: workspace.id,
    status: 'DRAFT',
    recommendation: null,
    generalFeedback: null,
    strengths: null,
    weaknesses: null,
    scores: workspace.competencies.map(({ competencyId }) => ({ competencyId, score: null, evidence: null })),
    questions: workspace.questions.map(({ questionId }) => ({ questionId, score: null, notAsked: false, note: null })),
    submittedAt: null,
    version: 0,
    createdAt: '2026-12-22T09:00:00Z',
    updatedAt: '2026-12-22T09:00:00Z',
  }
}

function text(value: string | null | undefined): string | null {
  return value == null || value.trim() === '' ? null : value.trim()
}

export function evaluationBackend(
  options: {
    roles?: ApplicationRole[]
    /** Evaluations of the logged-in user, by interview, created from the interview's workspace. */
    evaluations?: Record<number, (workspace: InterviewWorkspace) => Evaluation>
    /** Answers a request instead, when it returns a response. */
    override?: (request: RecordedRequest) => Response | undefined
    /** Holds a request until the promise resolves, then answers it with the backend's rules, when it returns one. */
    delay?: (request: RecordedRequest) => Promise<void> | undefined
  } = {},
) {
  const roles = options.roles ?? ['INTERVIEWER']
  const evaluations = new Map<number, Evaluation>()
  let nextId = 9101
  const recorded: RecordedRequest[] = []
  const workspaces = workspaceBackend(roles, (request) => {
    if (request.path.includes('/evaluations')) {
      recorded.push(request)
    }
    const answer = options.override?.(request)
    if (answer || !request.path.includes('/evaluations')) {
      return answer
    }
    if (!roles.includes('INTERVIEWER')) {
      return problemResponse(403, 'Access denied.')
    }
    const held = options.delay?.(request)
    return held ? held.then(() => handle(request)) : handle(request)
  })
  const interview = (id: number) => {
    const found = workspaces.stored.get(id)
    return found && found.interviewers.some((interviewer) => interviewer.id === ME) && VISIBLE.includes(found.status) ? found : undefined
  }
  for (const [interviewId, create] of Object.entries(options.evaluations ?? {})) {
    const workspace = workspaces.stored.get(Number(interviewId))
    if (workspace) {
      const created = create(workspace)
      evaluations.set(created.id, created)
    }
  }
  const ofInterview = (interviewId: number) => [...evaluations.values()].find((evaluation) => evaluation.interviewId === interviewId)

  function handle(request: RecordedRequest): Response {
    const mine = MINE.exec(request.path)
    if (mine) {
      const workspace = interview(Number(mine[1]))
      if (!workspace) {
        return problemResponse(404, `Interview ${mine[1]} was not found.`)
      }
      const existing = ofInterview(workspace.id)
      if (mine[2] !== undefined) {
        return existing ? jsonResponse(200, existing) : new Response(null, { status: 204 })
      }
      if (request.method !== 'POST') {
        return problemResponse(405, 'Method not allowed.')
      }
      if (workspace.status === 'SCHEDULED') {
        return problemResponse(409, 'An evaluation can be started once the interview is in progress.')
      }
      if (existing) {
        return problemResponse(409, 'You have already started an evaluation of this interview.')
      }
      const created = emptyEvaluation(workspace, nextId++)
      evaluations.set(created.id, created)
      return jsonResponse(201, created)
    }
    const one = ONE.exec(request.path)
    const evaluation = one ? evaluations.get(Number(one[1])) : undefined
    const workspace = evaluation ? interview(evaluation.interviewId) : undefined
    if (!one || !evaluation || !workspace) {
      return problemResponse(404, `Evaluation ${one?.[1]} was not found.`)
    }
    if (request.method === 'GET' && one[2] === undefined) {
      return jsonResponse(200, evaluation)
    }
    const body = request.body as Partial<UpdateEvaluationRequest>
    const calculated = (competencyId: number) => workspace.questions.some((question) => question.competencyId === competencyId)
    if (body.version !== evaluation.version) {
      return staleVersionResponse()
    }
    if (evaluation.status === 'SUBMITTED') {
      return problemResponse(409, 'A submitted evaluation cannot be changed.')
    }
    if (one[2] !== undefined) {
      const unmarked = evaluation.questions.filter((question) => question.score === null && !question.notAsked).length
      const unscored = evaluation.scores.filter((score) => score.score === null).length
      const missing = [
        ...(unmarked > 0 ? [`a score or "Not asked" for every question (${unmarked} missing)`] : []),
        ...(unscored > 0 ? [`a score for every competency, from at least one scored question where it has questions (${unscored} missing)`] : []),
        ...(evaluation.recommendation === null ? ['a recommendation'] : []),
        ...(evaluation.generalFeedback === null ? ['general feedback'] : []),
      ]
      if (missing.length > 0) {
        return problemResponse(409, `Before it can be submitted, the evaluation needs ${missing.join(', ')}. Save them first.`)
      }
      const submitted: Evaluation = { ...evaluation, status: 'SUBMITTED', submittedAt: NOW, updatedAt: NOW, version: evaluation.version + 1 }
      evaluations.set(submitted.id, submitted)
      return jsonResponse(200, submitted)
    }
    const errors = [
      ...(['generalFeedback', 'strengths', 'weaknesses'] as const)
        .filter((field) => (body[field]?.length ?? 0) > LIMITS[field])
        .map((field) => ({ field, message: `size must be between 0 and ${LIMITS[field]}` })),
      ...(body.scores ?? []).flatMap((score, index) => [
        ...((score.evidence?.length ?? 0) > LIMITS.evidence ? [{ field: `scores[${index}].evidence`, message: 'size must be between 0 and 2000' }] : []),
        ...(score.score !== null && (score.score < 1 || score.score > 5) ? [{ field: `scores[${index}].score`, message: 'must be between 1 and 5' }] : []),
        ...(score.score !== null && calculated(score.competencyId)
          ? [{ field: `scores[${index}].score`, message: "must be empty: it is calculated from the scores of the competency's questions" }]
          : []),
      ]),
      ...(body.questions ?? []).flatMap((question, index) => [
        ...((question.note?.length ?? 0) > LIMITS.note ? [{ field: `questions[${index}].note`, message: 'size must be between 0 and 2000' }] : []),
        ...(question.notAsked && question.score !== null ? [{ field: `questions[${index}].score`, message: 'must be empty for a question that was not asked' }] : []),
      ]),
    ]
    if (errors.length > 0) {
      return problemResponse(400, 'Invalid request.', errors)
    }
    const sent = new Map((body.scores ?? []).map((score) => [score.competencyId, score]))
    const marks = new Map((body.questions ?? []).map((question) => [question.questionId, question]))
    function meanOf(competencyId: number): number | null {
      const scores = workspace!.questions
        .filter((question) => question.competencyId === competencyId)
        .flatMap((question) => marks.get(question.questionId)?.score ?? [])
      return scores.length === 0 ? null : Math.round((scores.reduce((sum, score) => sum + score, 0) / scores.length) * 100) / 100
    }
    const content = {
      recommendation: body.recommendation ?? null,
      generalFeedback: text(body.generalFeedback),
      strengths: text(body.strengths),
      weaknesses: text(body.weaknesses),
      scores: workspace.competencies.map(({ competencyId }) => ({
        competencyId,
        score: calculated(competencyId) ? meanOf(competencyId) : (sent.get(competencyId)?.score ?? null),
        evidence: text(sent.get(competencyId)?.evidence),
      })),
      // Omitted questions are cleared (EVA-09)
      questions: workspace.questions.map(({ questionId }) => ({
        questionId,
        score: marks.get(questionId)?.score ?? null,
        notAsked: marks.get(questionId)?.notAsked ?? false,
        note: text(marks.get(questionId)?.note),
      })),
    }
    const { recommendation, generalFeedback, strengths, weaknesses, scores, questions } = evaluation
    // Saving the same content again keeps the version
    if (JSON.stringify(content) === JSON.stringify({ recommendation, generalFeedback, strengths, weaknesses, scores, questions })) {
      return jsonResponse(200, evaluation)
    }
    const saved: Evaluation = { ...evaluation, ...content, version: evaluation.version + 1, updatedAt: NOW }
    evaluations.set(saved.id, saved)
    return jsonResponse(200, saved)
  }

  /** The evaluation requests, as method and path. */
  const calls = () => recorded.map((request) => `${request.method} ${request.path}`)
  return { evaluations, requests: recorded, calls, stored: workspaces.stored }
}
