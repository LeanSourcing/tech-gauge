import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type {
  CompetencyReference,
  InterviewTemplate,
  TemplateCompetencyRequest,
  TemplateQuestion,
  TemplateQuestionRequest,
} from '../types'

const DRAFT = 401
const ACTIVE = 402
const ARCHIVED = 403
const EMPTY = 404
const SENIOR = { id: 161, code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true }
const LEAD = { id: 162, code: 'LEAD', name: 'Lead', displayOrder: 4, active: true }
const DEVELOPER = { id: 301, name: 'Senior Software Developer', seniorityLevelId: SENIOR.id, defaultDurationMinutes: 60, active: true }
const JAVA: CompetencyReference = { id: 193, name: 'Java and JVM', category: 'BACKEND', active: true }
const SQL: CompetencyReference = { id: 194, name: 'Database Design', category: 'DATA', active: true }
const LEADERSHIP: CompetencyReference = { id: 195, name: 'Leadership', category: 'LEADERSHIP', active: false }
const SPRING: CompetencyReference = { id: 196, name: 'Spring Framework', category: 'BACKEND', active: true }
const COMPETENCIES = [JAVA, SQL, LEADERSHIP, SPRING]
const PATH = /^\/api\/v1\/interview-templates\/(\d+)(\/competencies|\/questions)?$/

interface BankQuestion {
  id: number
  title: string
  competency: CompetencyReference
  level: typeof SENIOR
  currentVersionId: number
  currentVersionNumber: number
}

/** The question bank: active questions with their current versions. */
const BANK: BankQuestion[] = [
  { id: 501, title: 'How G1 garbage collection works', competency: JAVA, level: SENIOR, currentVersionId: 602, currentVersionNumber: 2 },
  { id: 502, title: 'Diagnosing a memory leak', competency: JAVA, level: SENIOR, currentVersionId: 612, currentVersionNumber: 1 },
  { id: 503, title: 'Finding and fixing an N+1 query', competency: SQL, level: SENIOR, currentVersionId: 622, currentVersionNumber: 1 },
  { id: 504, title: 'Virtual threads in practice', competency: JAVA, level: LEAD, currentVersionId: 632, currentVersionNumber: 3 },
  { id: 505, title: 'Choosing indexes', competency: SQL, level: SENIOR, currentVersionId: 642, currentVersionNumber: 1 },
]

function bankQuestion(id: number): BankQuestion {
  return BANK.find((question) => question.id === id)!
}

/** The list item of the question bank, as `GET /questions` returns it. */
function summary(question: BankQuestion) {
  return {
    id: question.id,
    title: question.title,
    competency: question.competency,
    type: 'THEORETICAL',
    difficulty: 'ADVANCED',
    estimatedDurationMinutes: 15,
    seniorityLevels: [question.level],
    tags: [],
    status: 'ACTIVE',
    currentVersionNumber: question.currentVersionNumber,
    version: 1,
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
  }
}

function templateQuestion(id: number, overrides: Partial<TemplateQuestion> = {}): TemplateQuestion {
  const question = bankQuestion(id)
  return {
    questionId: id,
    title: question.title,
    competency: question.competency,
    competencyInTemplate: true,
    type: 'THEORETICAL',
    difficulty: 'ADVANCED',
    estimatedDurationMinutes: 15,
    status: 'ACTIVE',
    questionVersionId: question.currentVersionId,
    versionNumber: question.currentVersionNumber,
    currentVersionNumber: question.currentVersionNumber,
    currentQuestionVersionId: question.currentVersionId,
    newerVersionAvailable: false,
    allocatedDurationMinutes: 10,
    ...overrides,
  }
}

function template(overrides: Partial<InterviewTemplate>): InterviewTemplate {
  return {
    id: ACTIVE,
    name: 'Technical Screening',
    description: null,
    engineeringRole: DEVELOPER,
    seniorityLevel: SENIOR,
    durationMinutes: 30,
    status: 'ACTIVE',
    competencyCount: 2,
    questionCount: 2,
    version: 3,
    createdAt: '2026-12-15T10:00:00Z',
    updatedAt: '2026-12-16T10:00:00Z',
    totalWeight: 100,
    totalAllocatedMinutes: 20,
    competencies: [
      { competency: JAVA, weight: 70, mandatory: true, minimumScore: 3, questionCount: 1 },
      { competency: SQL, weight: 30, mandatory: false, minimumScore: null, questionCount: 1 },
    ],
    questions: [templateQuestion(501), templateQuestion(503)],
    activationIssues: [],
    ...overrides,
  }
}

/** A draft with an inactive competency without questions, an outdated version, an archived question and one outside. */
function draft(): InterviewTemplate {
  return template({
    id: DRAFT,
    name: 'Architecture Interview',
    status: 'DRAFT',
    durationMinutes: 20,
    version: 1,
    competencies: [
      { competency: JAVA, weight: 60, mandatory: true, minimumScore: 3, questionCount: 2 },
      { competency: LEADERSHIP, weight: 40, mandatory: false, minimumScore: null, questionCount: 0 },
    ],
    questions: [
      templateQuestion(501, { questionVersionId: 601, versionNumber: 1, newerVersionAvailable: true, allocatedDurationMinutes: null }),
      templateQuestion(502, { status: 'ARCHIVED', allocatedDurationMinutes: 15 }),
      templateQuestion(503, { competencyInTemplate: false, allocatedDurationMinutes: 10 }),
    ],
    activationIssues: ['the competency Leadership has no questions'],
  })
}

/**
 * An in-memory backend for the template editors, with the backend's version checks, the read-only archived template
 * and the rule that an active template's weights must total 100. `override` answers a request instead.
 */
function backend(override: (request: RecordedRequest) => Response | undefined = () => undefined) {
  const templates = new Map<number, InterviewTemplate>([
    [DRAFT, draft()],
    [ACTIVE, template({})],
    [ARCHIVED, template({ id: ARCHIVED, name: 'Old screening', status: 'ARCHIVED', version: 5 })],
    [EMPTY, template({ id: EMPTY, name: 'Empty draft', status: 'DRAFT', version: 0, competencies: [], questions: [] })],
  ])
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles: ['TECHNICAL_ADMIN'] }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/competencies') {
      return jsonResponse(200, page(COMPETENCIES.filter((competency) => competency.active)))
    }
    if (request.path === '/api/v1/questions') {
      const { query } = request
      const found = BANK.filter((question) => String(question.competency.id) === query.get('competencyId'))
        .filter((question) => !query.get('seniorityLevelId') || String(question.level.id) === query.get('seniorityLevelId'))
        .filter((question) => !query.get('search') || question.title.toLowerCase().includes(query.get('search')!.toLowerCase()))
        .sort((a, b) => a.title.localeCompare(b.title))
      return jsonResponse(200, page(found.map(summary)))
    }
    const [, rawId, sub] = PATH.exec(request.path) ?? []
    const current = templates.get(Number(rawId))
    if (!current) {
      return problemResponse(404, 'The interview template was not found.')
    }
    if (request.method === 'GET') {
      return jsonResponse(200, current)
    }
    const body = request.body as { version: number; competencies?: TemplateCompetencyRequest[]; questions?: TemplateQuestionRequest[] }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    if (current.status === 'ARCHIVED') {
      return problemResponse(409, 'An archived template cannot be changed. Reactivate it first.')
    }
    let updated: InterviewTemplate
    if (sub === '/competencies') {
      const items = body.competencies ?? []
      const total = items.reduce((sum, item) => sum + item.weight, 0)
      if (current.status === 'ACTIVE' && total !== 100) {
        return problemResponse(400, 'Invalid request.', [
          { field: 'competencies', message: `an active template must stay complete: the competency weights total ${total} instead of 100` },
        ])
      }
      updated = {
        ...current,
        totalWeight: total,
        competencies: items.map((item) => ({
          competency: COMPETENCIES.find((competency) => competency.id === item.competencyId)!,
          weight: item.weight,
          mandatory: item.mandatory,
          minimumScore: item.minimumScore,
          questionCount: current.questions.filter((question) => question.competency.id === item.competencyId).length,
        })),
      }
    } else {
      updated = {
        ...current,
        questions: (body.questions ?? []).map((item) => {
          const existing = current.questions.find((question) => question.questionId === item.questionId)
          const question = existing ?? templateQuestion(item.questionId)
          const newest = item.questionVersionId === question.currentQuestionVersionId
          return {
            ...question,
            ...(newest ? { questionVersionId: question.currentQuestionVersionId, versionNumber: question.currentVersionNumber, newerVersionAvailable: false } : {}),
            allocatedDurationMinutes: item.allocatedDurationMinutes,
          }
        }),
      }
    }
    updated = { ...updated, version: current.version + 1 }
    templates.set(current.id, updated)
    return jsonResponse(200, updated)
  })
  const requests = (method: string, path?: string) =>
    stub.requests.filter((request) => request.method === method && (path === undefined || request.path === path))
  const saved = (id: number, sub: 'competencies' | 'questions') => requests('PUT', `/api/v1/interview-templates/${id}/${sub}`)
  const questionRequests = () => requests('GET', '/api/v1/questions')
  return { templates, saved, questionRequests }
}

function beforeUnload(): boolean {
  const event = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(event)
  return event.defaultPrevented
}

/** The editor's row; the editor's table comes before the question picker's. */
function rowOf(name: string): HTMLElement {
  const escaped = name.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
  return screen.getAllByRole('rowheader', { name: new RegExp(`^${escaped}`) })[0].closest('tr')!
}

function rowNames(table: HTMLElement): string[] {
  return within(table)
    .getAllByRole('rowheader')
    .map((header) => header.firstChild?.textContent ?? '')
}

describe('template details links to the editors', () => {
  test('offers both editors for drafts and active templates', async () => {
    backend()
    renderApp(`/interview-templates/${DRAFT}`)

    expect(await screen.findByRole('link', { name: 'Edit competencies' })).toHaveAttribute('href', `/interview-templates/${DRAFT}/competencies`)
    expect(screen.getByRole('link', { name: 'Edit questions' })).toHaveAttribute('href', `/interview-templates/${DRAFT}/questions`)
    expect(screen.queryByText(/cannot be edited here yet/)).not.toBeInTheDocument()
  })

  test('offers neither for an archived template', async () => {
    backend()
    renderApp(`/interview-templates/${ARCHIVED}`)

    await screen.findByRole('heading', { name: 'Old screening' })
    expect(screen.queryByRole('link', { name: 'Edit competencies' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit questions' })).not.toBeInTheDocument()
  })
})

describe('template competency editor', () => {
  test('shows the competency set with its weights, scores and question counts', async () => {
    backend()
    renderApp(`/interview-templates/${DRAFT}/competencies`)

    const table = await screen.findByRole('table', { name: 'Competencies of Architecture Interview, in display order' })
    expect(screen.getByRole('heading', { name: 'Competencies of Architecture Interview' })).toBeInTheDocument()
    expect(rowNames(table)).toEqual(['Java and JVM', 'Leadership'])
    expect(screen.getByLabelText('Weight of Java and JVM')).toHaveValue(60)
    expect(screen.getByLabelText('Java and JVM is mandatory')).toBeChecked()
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toHaveValue('3')
    expect(screen.getByLabelText('Minimum score of Leadership')).toBeDisabled()
    expect(rowOf('Leadership')).toHaveTextContent('(inactive)')
    expect(rowOf('Leadership')).toHaveTextContent('None')
    expect(rowOf('Java and JVM')).toHaveTextContent('2')
    expect(screen.getByText('Total weight: 100 of 100')).toBeInTheDocument()
    expect(screen.getByText('(the template can be activated when the total is 100)')).toBeInTheDocument()
  })

  test('adds, reorders and removes competencies and saves the whole set in order', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    const add = await screen.findByLabelText('Add competency')
    await waitFor(() => expect(add).toBeEnabled())
    // Active competencies not in the set
    expect(within(add).getAllByRole('option').map((option) => option.textContent)).toEqual([
      'Choose an active competency',
      'Database Design (Data)',
      'Spring Framework (Backend)',
    ])
    await user.selectOptions(add, 'Spring Framework (Backend)')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(screen.getByRole('status')).toHaveTextContent('Spring Framework added at the end of the list.')
    await user.clear(screen.getByLabelText('Weight of Java and JVM'))
    await user.type(screen.getByLabelText('Weight of Java and JVM'), '45')
    await user.type(screen.getByLabelText('Weight of Spring Framework'), '15')
    expect(screen.getByText('Total weight: 100 of 100')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Move Spring Framework up' }))
    expect(screen.getByRole('status')).toHaveTextContent('Spring Framework moved to position 2 of 3.')
    expect(screen.getByRole('button', { name: 'Move Spring Framework up' })).toHaveFocus()
    await user.click(screen.getByLabelText('Spring Framework is mandatory'))
    await user.selectOptions(screen.getByLabelText('Minimum score of Spring Framework'), '4')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(await screen.findByRole('heading', { name: 'Architecture Interview' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The competencies have been saved.')
    expect(saved(DRAFT, 'competencies')[0].body).toEqual({
      competencies: [
        { competencyId: JAVA.id, weight: 45, mandatory: true, minimumScore: 3 },
        { competencyId: SPRING.id, weight: 15, mandatory: true, minimumScore: 4 },
        { competencyId: LEADERSHIP.id, weight: 40, mandatory: false, minimumScore: null },
      ],
      version: 1,
    })
  })

  test('clears the minimum score when a competency stops being mandatory', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    await user.click(await screen.findByLabelText('Java and JVM is mandatory'))
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toBeDisabled()
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toHaveValue('')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    await screen.findByRole('heading', { name: 'Architecture Interview' })
    expect((saved(DRAFT, 'competencies')[0].body as { competencies: TemplateCompetencyRequest[] }).competencies[0]).toEqual({
      competencyId: JAVA.id,
      weight: 60,
      mandatory: false,
      minimumScore: null,
    })
  })

  test('removes a competency and moves the focus to the add select', async () => {
    backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    const add = await screen.findByLabelText('Add competency')
    await waitFor(() => expect(add).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Remove Leadership' }))

    expect(screen.queryByRole('rowheader', { name: /^Leadership/ })).not.toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('Leadership removed.')
    expect(add).toHaveFocus()
    expect(screen.getByText(/Removing a competency keeps its questions in the template/)).toBeInTheDocument()
  })

  test('checks the weights in the browser before saving', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    const weight = await screen.findByLabelText('Weight of Java and JVM')
    await user.clear(weight)
    expect(screen.getByText('Total weight: 40 of 100')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(screen.getByText('Enter a whole number from 1 to 100.')).toBeInTheDocument()
    expect(weight).toHaveAttribute('aria-invalid', 'true')
    expect(weight).toHaveFocus()
    expect(screen.getByText('Some competencies have errors. They are shown in their rows.')).toBeInTheDocument()

    await user.type(weight, '61')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))
    expect(screen.getByText('The weights must not total more than 100; they total 101.')).toBeInTheDocument()
    expect(saved(DRAFT, 'competencies')).toHaveLength(0)
  })

  test('requires an active template to keep a total of 100', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/competencies`)

    const weight = await screen.findByLabelText('Weight of Database Design')
    expect(screen.getByText(/This template is active, so it must stay complete/)).toBeInTheDocument()
    await user.clear(weight)
    await user.type(weight, '20')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(screen.getByText('The template is active, so the weights must total 100; they total 90.').closest('[role="alert"]')).toHaveFocus()
    expect(saved(ACTIVE, 'competencies')).toHaveLength(0)
  })

  test("shows the backend's errors on the rows they belong to and on the list", async () => {
    const { saved } = backend((request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'Invalid request.', [
            { field: 'competencies[0].competencyId', message: 'refers to an inactive competency' },
            { field: 'competencies', message: 'an active template must stay complete: the competency Leadership has no questions' },
          ])
        : undefined,
    )
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    // The first submitted row is Leadership once it has been moved up
    await user.click(await screen.findByRole('button', { name: 'Move Leadership up' }))
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(await within(rowOf('Leadership')).findByText('refers to an inactive competency')).toBeInTheDocument()
    // The list error comes first on the page, so it gets the focus; the row's Remove button describes its error
    expect(screen.getByRole('button', { name: 'Remove Leadership' })).toHaveAccessibleDescription('refers to an inactive competency')
    expect(within(rowOf('Java and JVM')).queryByText('refers to an inactive competency')).not.toBeInTheDocument()
    expect(screen.getByText('An active template must stay complete: the competency Leadership has no questions.')).toBeInTheDocument()
    expect(saved(DRAFT, 'competencies')).toHaveLength(1)
  })

  test('says when someone else saved the template first and loads the latest version', async () => {
    const { templates } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`)

    const weight = await screen.findByLabelText('Weight of Java and JVM')
    templates.set(DRAFT, { ...draft(), version: 2, competencies: [draft().competencies[0]] })
    await user.clear(weight)
    await user.type(weight, '50')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))
    await waitFor(() => expect(screen.queryByRole('rowheader', { name: /^Leadership/ })).not.toBeInTheDocument())
    expect(screen.getByLabelText('Weight of Java and JVM')).toHaveValue(60)
  })

  test('asks before discarding changes, but not when there are none', async () => {
    const locations: string[] = []
    backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/competencies`, { onLocation: (location) => locations.push(location.pathname) })

    const weight = await screen.findByLabelText('Weight of Java and JVM')
    expect(beforeUnload()).toBe(false)
    await user.type(weight, '0')
    expect(beforeUnload()).toBe(true)
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Discard changes' }))

    expect(await screen.findByRole('heading', { name: 'Architecture Interview' })).toBeInTheDocument()
    expect(locations.at(-1)).toBe(`/interview-templates/${DRAFT}`)
  })

  test('stops adding competencies when the set is full', async () => {
    backend((request) =>
      request.method === 'GET' && request.path === `/api/v1/interview-templates/${DRAFT}`
        ? jsonResponse(
            200,
            template({
              id: DRAFT,
              status: 'DRAFT',
              competencies: Array.from({ length: 50 }, (_, index) => ({
                competency: { ...JAVA, id: 2000 + index, name: `Competency ${index + 1}` },
                weight: 2,
                mandatory: false,
                minimumScore: null,
                questionCount: 0,
              })),
            }),
          )
        : undefined,
    )
    renderApp(`/interview-templates/${DRAFT}/competencies`)

    expect(await screen.findByText('A template can have at most 50 competencies.')).toBeInTheDocument()
    expect(screen.getByLabelText('Add competency')).toBeDisabled()
  })

  test('is not offered for an archived template', async () => {
    backend()
    renderApp(`/interview-templates/${ARCHIVED}/competencies`)

    expect(await screen.findByText(/Old screening is archived and cannot be changed/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save competencies' })).not.toBeInTheDocument()
  })
})

describe('template question editor', () => {
  test('shows the questions with their minutes, versions and flags, and the time allotted', async () => {
    backend()
    renderApp(`/interview-templates/${DRAFT}/questions`)

    const table = await screen.findByRole('table', { name: 'Questions of Architecture Interview, in interview order' })
    expect(rowNames(table)).toEqual(['How G1 garbage collection works', 'Diagnosing a memory leak', 'Finding and fixing an N+1 query'])
    expect(screen.getByLabelText('Minutes for How G1 garbage collection works')).toHaveValue(null)
    expect(screen.getByLabelText('Minutes for Diagnosing a memory leak')).toHaveValue(15)
    expect(screen.getByLabelText('Minutes for Diagnosing a memory leak')).toHaveAccessibleDescription('Estimated 15')
    expect(rowOf('How G1 garbage collection works')).toHaveTextContent('Version 1')
    expect(screen.getByLabelText('Use version 2 of How G1 garbage collection works')).not.toBeChecked()
    expect(screen.queryByLabelText(/Use version \d of Diagnosing/)).not.toBeInTheDocument()
    expect(rowOf('Diagnosing a memory leak')).toHaveTextContent('Archived question')
    expect(rowOf('Finding and fixing an N+1 query')).toHaveTextContent('Not in the template')
    expect(screen.getByText('Time allotted: 25 of 20 minutes')).toBeInTheDocument()
    expect(screen.getByText('Longer than the interview')).toBeInTheDocument()
  })

  test("offers the active questions of the template's competencies for its seniority level", async () => {
    const { questionRequests } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    // The first competency without questions is chosen first
    const competency = await screen.findByLabelText('Competency')
    expect(competency).toHaveValue(String(LEADERSHIP.id))
    expect(within(competency).getAllByRole('option').map((option) => option.textContent)).toEqual([
      'Java and JVM',
      'Leadership (inactive) – no questions yet',
    ])
    expect(await screen.findByText('No active questions match. Try another title or all seniority levels.')).toBeInTheDocument()
    expect(Object.fromEntries(questionRequests()[0].query)).toMatchObject({
      competencyId: String(LEADERSHIP.id),
      seniorityLevelId: String(SENIOR.id),
      status: 'ACTIVE',
      page: '0',
    })

    await user.selectOptions(competency, 'Java and JVM')
    const results = await screen.findByRole('table', { name: 'Active questions to add, sorted by title' })
    expect(rowNames(results)).toEqual(['Diagnosing a memory leak', 'How G1 garbage collection works'])
    expect(within(results).getByRole('button', { name: 'How G1 garbage collection works added' })).toHaveAttribute('aria-disabled', 'true')

    await user.click(screen.getByLabelText('Only questions for Senior'))
    await waitFor(() => expect(rowNames(results)).toContain('Virtual threads in practice'))
    expect(questionRequests().at(-1)?.query.has('seniorityLevelId')).toBe(false)

    await user.type(screen.getByLabelText('Title'), 'virtual')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await waitFor(() => expect(rowNames(results)).toEqual(['Virtual threads in practice']))
    expect(questionRequests().at(-1)?.query.get('search')).toBe('virtual')
  })

  test('adds a question at the end and saves the whole list in order', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/questions`)

    // Both competencies have questions, so the first one is chosen
    const results = await screen.findByRole('table', { name: 'Active questions to add, sorted by title' })
    const add = within(results).getByRole('button', { name: 'Add Diagnosing a memory leak' })
    await user.click(add)

    expect(screen.getByRole('status')).toHaveTextContent('Diagnosing a memory leak added at the end of the list.')
    expect(add).toHaveAccessibleName('Diagnosing a memory leak added')
    expect(add).toHaveFocus()
    const table = screen.getByRole('table', { name: 'Questions of Technical Screening, in interview order' })
    expect(rowNames(table).at(-1)).toBe('Diagnosing a memory leak')
    await user.type(screen.getByLabelText('Minutes for Diagnosing a memory leak'), '5')
    expect(screen.getByText('Time allotted: 25 of 30 minutes')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Move Diagnosing a memory leak up' }))
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    expect(await screen.findByRole('heading', { name: 'Technical Screening' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The questions have been saved.')
    expect(saved(ACTIVE, 'questions')[0].body).toEqual({
      questions: [
        { questionId: 501, questionVersionId: null, allocatedDurationMinutes: 10 },
        { questionId: 502, questionVersionId: null, allocatedDurationMinutes: 5 },
        { questionId: 503, questionVersionId: null, allocatedDurationMinutes: 10 },
      ],
      version: 3,
    })
  })

  test('takes the newest version of a question only when asked to', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    await user.click(await screen.findByLabelText('Use version 2 of How G1 garbage collection works'))
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    await screen.findByRole('heading', { name: 'Architecture Interview' })
    // The archived question and the one outside the template's competencies are kept as they are
    expect((saved(DRAFT, 'questions')[0].body as { questions: TemplateQuestionRequest[] }).questions).toEqual([
      { questionId: 501, questionVersionId: 602, allocatedDurationMinutes: null },
      { questionId: 502, questionVersionId: null, allocatedDurationMinutes: 15 },
      { questionId: 503, questionVersionId: null, allocatedDurationMinutes: 10 },
    ])
    expect(rowOf('How G1 garbage collection works')).toHaveTextContent('Version 2')
    expect(rowOf('How G1 garbage collection works')).not.toHaveTextContent('available')
  })

  test('removes questions and moves the focus to the question picker', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    await user.click(await screen.findByRole('button', { name: 'Remove Diagnosing a memory leak' }))
    expect(screen.getByRole('status')).toHaveTextContent('Diagnosing a memory leak removed.')
    expect(screen.getByRole('heading', { name: 'Add questions' })).toHaveFocus()
    await user.click(screen.getByRole('button', { name: 'Remove Finding and fixing an N+1 query' }))
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    await screen.findByRole('heading', { name: 'Architecture Interview' })
    expect((saved(DRAFT, 'questions')[0].body as { questions: TemplateQuestionRequest[] }).questions).toEqual([
      { questionId: 501, questionVersionId: null, allocatedDurationMinutes: null },
    ])
  })

  test('gives a question removed and added again its saved version back', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    await user.click(await screen.findByRole('button', { name: 'Remove How G1 garbage collection works' }))
    await user.selectOptions(screen.getByLabelText('Competency'), 'Java and JVM')
    const results = await screen.findByRole('table', { name: 'Active questions to add, sorted by title' })
    await user.click(await within(results).findByRole('button', { name: 'Add How G1 garbage collection works' }))

    // The backend keeps the version the template already had, so the row shows it, not the current one
    expect(rowOf('How G1 garbage collection works')).toHaveTextContent('Version 1')
    expect(screen.getByLabelText('Use version 2 of How G1 garbage collection works')).not.toBeChecked()
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    await screen.findByRole('heading', { name: 'Architecture Interview' })
    expect((saved(DRAFT, 'questions')[0].body as { questions: TemplateQuestionRequest[] }).questions.at(-1)).toEqual({
      questionId: 501,
      questionVersionId: null,
      allocatedDurationMinutes: null,
    })
  })

  test('moves the focus to the Remove button of a question the backend refuses', async () => {
    backend((request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'Invalid request.', [{ field: 'questions[1].questionId', message: 'refers to a question that is not active' }])
        : undefined,
    )
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    await user.click(await screen.findByRole('button', { name: 'Save questions' }))

    const remove = await screen.findByRole('button', { name: 'Remove Diagnosing a memory leak' })
    await waitFor(() => expect(remove).toHaveFocus())
    expect(remove).toHaveAccessibleDescription('refers to a question that is not active')
    expect(screen.getByText('Some questions have errors. They are shown in their rows.')).toBeInTheDocument()
  })

  test('checks the minutes in the browser before saving', async () => {
    const { saved } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    const minutes = await screen.findByLabelText('Minutes for Diagnosing a memory leak')
    await user.clear(minutes)
    await user.type(minutes, '121')
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    expect(screen.getByText('Enter a whole number from 1 to 120, or leave it empty.')).toBeInTheDocument()
    expect(minutes).toHaveAttribute('aria-invalid', 'true')
    expect(minutes).toHaveFocus()
    expect(saved(DRAFT, 'questions')).toHaveLength(0)
  })

  test("shows the backend's errors on the rows they belong to and on the list", async () => {
    backend((request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'Invalid request.', [
            { field: 'questions[1].questionVersionId', message: "must be the version already in the template or the question's current version" },
            { field: 'questions', message: 'an active template must stay complete: the competency Database Design has no questions' },
          ])
        : undefined,
    )
    const { user } = renderApp(`/interview-templates/${ACTIVE}/questions`)

    await user.click(await screen.findByRole('button', { name: 'Move Finding and fixing an N+1 query up' }))
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    expect(
      await within(rowOf('How G1 garbage collection works')).findByText(
        "must be the version already in the template or the question's current version",
      ),
    ).toBeInTheDocument()
    expect(screen.getByText('An active template must stay complete: the competency Database Design has no questions.')).toBeInTheDocument()
    expect(screen.getByText(/This template is active, so it must stay complete/)).toBeInTheDocument()
  })

  test('says when someone else saved the template first', async () => {
    const { templates } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`)

    await screen.findByRole('table', { name: /^Questions of/ })
    templates.set(DRAFT, { ...draft(), version: 2 })
    await user.click(screen.getByRole('button', { name: 'Remove Diagnosing a memory leak' }))
    await user.click(screen.getByRole('button', { name: 'Save questions' }))

    expect(await screen.findByText(/Someone else changed this item/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))
    expect(await screen.findByRole('rowheader', { name: /^Diagnosing a memory leak/ })).toBeInTheDocument()
  })

  test('pages through the questions to add', async () => {
    const { questionRequests } = backend((request) =>
      request.path === '/api/v1/questions'
        ? jsonResponse(200, page([summary(bankQuestion(Number(request.query.get('page')) === 0 ? 502 : 504))], Number(request.query.get('page')), 2))
        : undefined,
    )
    const { user } = renderApp(`/interview-templates/${ACTIVE}/questions`)

    await screen.findByRole('rowheader', { name: 'Diagnosing a memory leak' })
    await user.click(within(screen.getByRole('navigation', { name: 'Pagination' })).getByRole('button', { name: 'Next' }))

    expect(await screen.findByRole('rowheader', { name: 'Virtual threads in practice' })).toBeInTheDocument()
    expect(questionRequests().at(-1)?.query.get('page')).toBe('1')
  })

  test('stops adding questions when the list is full', async () => {
    backend((request) =>
      request.method === 'GET' && request.path === `/api/v1/interview-templates/${ACTIVE}`
        ? jsonResponse(
            200,
            template({
              questions: Array.from({ length: 50 }, (_, index) =>
                templateQuestion(503, { questionId: 1000 + index, title: `Question ${index + 1}`, allocatedDurationMinutes: null }),
              ),
            }),
          )
        : undefined,
    )
    renderApp(`/interview-templates/${ACTIVE}/questions`)

    const add = await screen.findByRole('button', { name: 'Add Diagnosing a memory leak' })
    expect(add).toHaveAttribute('aria-disabled', 'true')
    expect(screen.getByText('The list is full. Remove a question to add another.')).toBeInTheDocument()
    expect(screen.getByText('A template can have at most 50 questions.')).toBeInTheDocument()
  })

  test('asks to add competencies first when the template has none', async () => {
    const { questionRequests } = backend()
    renderApp(`/interview-templates/${EMPTY}/questions`)

    expect(await screen.findByText('The template has no competencies yet. Add them on the competencies page first.')).toBeInTheDocument()
    expect(screen.getByText('No questions yet. Add them below.')).toBeInTheDocument()
    expect(questionRequests()).toHaveLength(0)
  })

  test('asks before discarding changes', async () => {
    const locations: string[] = []
    backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}/questions`, { onLocation: (location) => locations.push(location.pathname) })

    await user.click(await screen.findByRole('button', { name: 'Move Diagnosing a memory leak down' }))
    expect(beforeUnload()).toBe(true)
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(screen.getByRole('button', { name: 'Save questions' })).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Move Diagnosing a memory leak up' }))
    expect(beforeUnload()).toBe(false)
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(await screen.findByRole('heading', { name: 'Architecture Interview' })).toBeInTheDocument()
    expect(locations.at(-1)).toBe(`/interview-templates/${DRAFT}`)
  })

  test('is not offered for an archived template', async () => {
    backend()
    renderApp(`/interview-templates/${ARCHIVED}/questions`)

    expect(await screen.findByText(/Old screening is archived and cannot be changed/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save questions' })).not.toBeInTheDocument()
  })
})
