import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { CompetencyReference, EngineeringRoleReference, InterviewTemplate, TemplateQuestion } from '../types'

const DRAFT = 401
const ACTIVE = 402
const ARCHIVED = 403
const SENIOR = { id: 161, code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true }
const LEAD = { id: 162, code: 'LEAD', name: 'Lead', displayOrder: 4, active: true }
const DEVELOPER: EngineeringRoleReference = { id: 301, name: 'Senior Software Developer', seniorityLevelId: SENIOR.id, defaultDurationMinutes: 90, active: true }
const ARCHITECT: EngineeringRoleReference = { id: 302, name: 'Software Architect', seniorityLevelId: LEAD.id, defaultDurationMinutes: 120, active: true }
const RETIRED: EngineeringRoleReference = { id: 303, name: 'Retired role', seniorityLevelId: SENIOR.id, defaultDurationMinutes: 60, active: false }
const JAVA: CompetencyReference = { id: 193, name: 'Java and JVM', category: 'BACKEND', active: true }
const LEADERSHIP: CompetencyReference = { id: 195, name: 'Leadership', category: 'LEADERSHIP', active: false }
const SQL: CompetencyReference = { id: 194, name: 'Database Design', category: 'DATA', active: true }
const PATH = /^\/api\/v1\/interview-templates(?:\/([^/]+))?(\/status)?$/

function templateQuestion(overrides: Partial<TemplateQuestion> = {}): TemplateQuestion {
  return {
    questionId: 501,
    title: 'How G1 garbage collection works',
    competency: JAVA,
    competencyInTemplate: true,
    type: 'THEORETICAL',
    difficulty: 'ADVANCED',
    estimatedDurationMinutes: 15,
    status: 'ACTIVE',
    questionVersionId: 601,
    versionNumber: 2,
    currentVersionNumber: 2,
    currentQuestionVersionId: 601,
    newerVersionAvailable: false,
    allocatedDurationMinutes: 10,
    ...overrides,
  }
}

function template(overrides: Partial<InterviewTemplate> = {}): InterviewTemplate {
  return {
    id: ACTIVE,
    name: 'Technical Screening',
    description: 'Initial technical assessment',
    engineeringRole: DEVELOPER,
    seniorityLevel: SENIOR,
    durationMinutes: 30,
    status: 'ACTIVE',
    competencyCount: 1,
    questionCount: 1,
    version: 3,
    createdAt: '2026-12-15T10:00:00Z',
    updatedAt: '2026-12-16T10:00:00Z',
    totalWeight: 100,
    totalAllocatedMinutes: 10,
    competencies: [{ competency: JAVA, weight: 100, mandatory: true, minimumScore: 3, questionCount: 1 }],
    questions: [templateQuestion()],
    activationIssues: [],
    ...overrides,
  }
}

/** A draft with every flag: an older version, an archived question, a question outside the template's competencies. */
function draft(): InterviewTemplate {
  return template({
    id: DRAFT,
    name: 'Architecture Interview',
    description: null,
    engineeringRole: ARCHITECT,
    seniorityLevel: LEAD,
    durationMinutes: 90,
    status: 'DRAFT',
    competencyCount: 2,
    questionCount: 3,
    version: 1,
    totalWeight: 100,
    totalAllocatedMinutes: 25,
    competencies: [
      { competency: JAVA, weight: 60, mandatory: true, minimumScore: 3, questionCount: 2 },
      { competency: LEADERSHIP, weight: 40, mandatory: false, minimumScore: null, questionCount: 0 },
    ],
    questions: [
      templateQuestion({ versionNumber: 1, newerVersionAvailable: true, allocatedDurationMinutes: null }),
      templateQuestion({ questionId: 502, title: 'Diagnosing a memory leak', type: 'CODING', status: 'ARCHIVED', allocatedDurationMinutes: 15 }),
      templateQuestion({ questionId: 503, title: 'Finding and fixing an N+1 query', competency: SQL, competencyInTemplate: false, type: 'CODING', difficulty: 'INTERMEDIATE', allocatedDurationMinutes: 10 }),
    ],
    activationIssues: [
      'the competency Leadership has no questions',
      'the question Finding and fixing an N+1 query belongs to a competency that is not in the template',
    ],
  })
}

/**
 * An in-memory backend for interview templates with the backend's rules for versions, archived templates and
 * activation. `override` answers a request instead, when it returns a response.
 */
function backend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  override: (request: RecordedRequest) => Response | undefined = () => undefined,
) {
  const templates = new Map<number, InterviewTemplate>([
    [DRAFT, draft()],
    [ACTIVE, template()],
    [ARCHIVED, template({ id: ARCHIVED, name: 'Old screening', status: 'ARCHIVED', version: 5 })],
  ])
  const engineeringRoles = [ARCHITECT, RETIRED, DEVELOPER].map((role) => ({
    ...role,
    seniorityLevel: role.seniorityLevelId === LEAD.id ? LEAD : SENIOR,
  }))
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/seniority-levels') {
      return jsonResponse(200, page([SENIOR, LEAD]))
    }
    if (request.path === '/api/v1/engineering-roles') {
      const active = request.query.get('active')
      return jsonResponse(200, page(engineeringRoles.filter((role) => active === null || String(role.active) === active)))
    }
    if (!roles.includes('TECHNICAL_ADMIN')) {
      return problemResponse(403, 'Access denied.')
    }
    const [, rawId, sub] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    const body = request.body as Record<string, unknown>
    const current = id ? templates.get(id) : undefined
    if (request.method === 'GET') {
      if (id) {
        return current ? jsonResponse(200, current) : problemResponse(404, 'The interview template was not found.')
      }
      const { query } = request
      const found = [...templates.values()]
        .filter((item) => !query.get('status') || item.status === query.get('status'))
        .filter((item) => !query.get('engineeringRoleId') || String(item.engineeringRole.id) === query.get('engineeringRoleId'))
        .filter((item) => !query.get('seniorityLevelId') || String(item.seniorityLevel.id) === query.get('seniorityLevelId'))
        .filter((item) => !query.get('search') || item.name.toLowerCase().includes(query.get('search')!.toLowerCase()))
        .sort((a, b) => a.name.localeCompare(b.name))
      return jsonResponse(200, page(found))
    }
    const roleOf = (roleId: unknown) => [DEVELOPER, ARCHITECT, RETIRED].find((role) => role.id === roleId) ?? DEVELOPER
    if (request.method === 'POST') {
      const role = roleOf(body.engineeringRoleId)
      const created = template({
        id: 999,
        name: String(body.name),
        description: (body.description as string | null) ?? null,
        engineeringRole: role,
        seniorityLevel: role === ARCHITECT ? LEAD : SENIOR,
        durationMinutes: (body.durationMinutes as number | null) ?? role.defaultDurationMinutes,
        status: 'DRAFT',
        version: 0,
        questionCount: 0,
        totalAllocatedMinutes: 0,
        questions: [],
        competencies: [{ competency: JAVA, weight: 100, mandatory: true, minimumScore: 3, questionCount: 0 }],
        activationIssues: ['it has no questions', 'the competency Java and JVM has no questions'],
      })
      templates.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!current) {
      return problemResponse(404, 'The interview template was not found.')
    }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    let updated: InterviewTemplate
    if (sub === '/status') {
      const target = body.status as InterviewTemplate['status']
      if (target === 'ACTIVE' && current.activationIssues.length > 0) {
        return problemResponse(409, `The template cannot be activated: ${current.activationIssues.join('; ')}.`)
      }
      updated = { ...current, status: target, activationIssues: [] }
    } else {
      if (current.status === 'ARCHIVED') {
        return problemResponse(409, 'An archived template cannot be changed. Reactivate it first.')
      }
      const role = roleOf(body.engineeringRoleId)
      updated = {
        ...current,
        name: String(body.name),
        description: (body.description as string | null) ?? null,
        engineeringRole: role,
        seniorityLevel: role === ARCHITECT ? LEAD : SENIOR,
        durationMinutes: body.durationMinutes as number,
      }
    }
    updated = { ...updated, version: current.version + 1 }
    templates.set(current.id, updated)
    return jsonResponse(200, updated)
  })
  const requests = (method: string) => stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  return { templates, requests }
}

describe('interview template access', () => {
  test('is offered to technical administrators', async () => {
    backend()
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Interview templates' })).toHaveAttribute('href', '/interview-templates')
  })

  test.each<ApplicationRole>(['HR', 'INTERVIEWER', 'HIRING_MANAGER'])('is neither offered nor shown to %s', async (role) => {
    const { requests } = backend([role])
    renderApp(`/interview-templates/${ACTIVE}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Interview templates' })).not.toBeInTheDocument()
    expect(requests('GET')).toHaveLength(0)
  })
})

describe('interview template list', () => {
  test('shows the templates with their role, level, size and status, and opens them', async () => {
    backend()
    const { user } = renderApp('/interview-templates')

    const table = await screen.findByRole('table', { name: 'Interview templates, 3 in total' })
    const rows = within(table).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('Architecture InterviewSoftware ArchitectLead90 min23Draft')
    expect(rows[2]).toHaveTextContent('Old screeningSenior Software DeveloperSenior30 min11Archived')
    expect(rows[3]).toHaveTextContent('Technical ScreeningSenior Software DeveloperSenior30 min11Active')
    expect(screen.getByRole('link', { name: 'New interview template' })).toHaveAttribute('href', '/interview-templates/new')

    await user.click(within(table).getByRole('link', { name: 'Technical Screening' }))
    expect(await screen.findByRole('heading', { name: 'Technical Screening' })).toBeInTheDocument()
  })

  test('filters by status, role and seniority level, keeps them in the address and ignores invalid values', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interview-templates?engineeringRoleId=x&status=PUBLISHED')

    await screen.findByRole('rowheader', { name: 'Technical Screening' })
    expect(requests('GET')[0].query.has('engineeringRoleId')).toBe(false)
    expect(requests('GET')[0].query.has('status')).toBe(false)
    expect(screen.getByRole('option', { name: 'Retired role (inactive)' })).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Status'), 'Active')
    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(1))
    expect(requests('GET').at(-1)?.query.get('status')).toBe('ACTIVE')
    await user.selectOptions(screen.getByLabelText('Status'), 'All')
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'Software Architect')
    expect(await screen.findByRole('table', { name: 'Interview templates, 1 in total' })).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('engineeringRoleId')).toBe(String(ARCHITECT.id))
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'All')
    await user.selectOptions(screen.getByLabelText('Seniority level'), 'Senior')
    expect(await screen.findByRole('table', { name: 'Interview templates, 2 in total' })).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('seniorityLevelId')).toBe(String(SENIOR.id))
  })

  test('searches by name and says when nothing matches', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interview-templates')

    await screen.findByRole('rowheader', { name: 'Technical Screening' })
    await user.type(screen.getByLabelText('Search names'), 'behavioural')
    await user.click(screen.getByRole('button', { name: 'Search' }))

    expect(await screen.findByText('No interview templates match the search.')).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('search')).toBe('behavioural')
  })

  test('says when there are no templates yet', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.path === '/api/v1/interview-templates' ? jsonResponse(200, page([])) : undefined,
    )
    renderApp('/interview-templates')

    expect(await screen.findByText('There are no interview templates yet.')).toBeInTheDocument()
  })
})

describe('interview template details', () => {
  test('shows the template, its competencies and its questions without their content', async () => {
    backend()
    renderApp(`/interview-templates/${ACTIVE}`)

    expect(await screen.findByRole('heading', { name: 'Technical Screening' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Senior Software Developer' })).toHaveAttribute('href', `/engineering-roles/${DEVELOPER.id}`)
    expect(screen.getByText('10 of 30 minutes')).toBeInTheDocument()
    expect(screen.getByText('Initial technical assessment')).toBeInTheDocument()
    expect(screen.getByText('Total weight: 100 of 100')).toBeInTheDocument()
    const competencies = screen.getByRole('table', { name: 'Competencies of Technical Screening, in display order' })
    expect(within(competencies).getAllByRole('row')[1]).toHaveTextContent('Java and JVMBackend100%Yes31')
    const questions = screen.getByRole('table', { name: 'Questions of Technical Screening, in interview order' })
    expect(within(questions).getAllByRole('row')[1]).toHaveTextContent(
      'How G1 garbage collection worksJava and JVMTheoreticalAdvanced10 (estimated 15)Version 2–',
    )
    expect(within(questions).getByRole('link', { name: 'How G1 garbage collection works' })).toHaveAttribute('href', '/questions/501')
    expect(screen.queryByText(/Expected answer/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Edit details' })).toHaveAttribute('href', `/interview-templates/${ACTIVE}/edit`)
    expect(screen.getByRole('button', { name: 'Archive' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Activate' })).not.toBeInTheDocument()
  })

  test('marks newer versions, archived questions, competencies without questions and questions outside the competencies', async () => {
    backend()
    renderApp(`/interview-templates/${DRAFT}`)

    const competencies = await screen.findByRole('table', { name: /^Competencies of Architecture Interview/ })
    const [, java, leadership] = within(competencies).getAllByRole('row')
    expect(java).toHaveTextContent('Java and JVMBackend60%Yes32')
    expect(leadership).toHaveTextContent('Leadership (inactive)Leadership40%No–No questions')
    const [, g1, leak, n1] = within(screen.getByRole('table', { name: /^Questions of Architecture Interview/ })).getAllByRole('row')
    expect(g1).toHaveTextContent('– (estimated 15)Version 1 Version 2 available')
    expect(leak).toHaveTextContent('Archived question')
    expect(n1).toHaveTextContent('Database DesignCodingIntermediate10 (estimated 15)Version 2 Competency not in the template')
    expect(screen.getByText('No description')).toBeInTheDocument()
  })

  test('lists what prevents activation and disables Activate until it is resolved', async () => {
    const { requests } = backend()
    renderApp(`/interview-templates/${DRAFT}`)

    const activate = await screen.findByRole('button', { name: 'Activate' })
    expect(activate).toBeDisabled()
    expect(activate).toHaveAccessibleDescription(
      'The template can be activated when these are resolved: The competency Leadership has no questions. The question Finding and fixing an N+1 query belongs to a competency that is not in the template.',
    )
    expect(screen.getByRole('button', { name: 'Archive' })).toBeEnabled()
    expect(requests('PATCH')).toHaveLength(0)
  })

  test('activates a complete draft', async () => {
    const { templates, requests } = backend()
    templates.set(DRAFT, { ...draft(), activationIssues: [] })
    const { user } = renderApp(`/interview-templates/${DRAFT}`)

    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template is now active and can be used for interviews.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ACTIVE', version: 1 })
    expect(screen.getByText('Active', { selector: 'dd *' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Activate' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Archive' })).toBeEnabled()
  })

  test('shows why the backend refused the activation', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH' ? problemResponse(409, 'The template cannot be activated: the engineering role Software Architect is inactive.') : undefined,
    )
    const { user } = renderApp(`/interview-templates/${ARCHIVED}`)

    await user.click(await screen.findByRole('button', { name: 'Reactivate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('the engineering role Software Architect is inactive')
    expect(screen.getByText('Archived', { selector: 'dd *' })).toBeInTheDocument()
  })

  test('archives after confirmation, then is read-only until reactivated', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}`)

    await user.click(await screen.findByRole('button', { name: 'Archive' }))
    const dialog = screen.getByRole('dialog', { name: 'Archive this interview template?' })
    expect(dialog).toHaveTextContent('Interviews that already use it keep their copy.')
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(requests('PATCH')).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Archive' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Archive' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template has been archived.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ARCHIVED', version: 3 })
    expect(screen.getByText('Archived templates cannot be changed. Reactivate the template to change it.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit details' })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Reactivate' }))
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template is now active'))
    expect(requests('PATCH')[1].body).toEqual({ status: 'ACTIVE', version: 4 })
    expect(screen.getByRole('link', { name: 'Edit details' })).toBeInTheDocument()
  })

  test('offers the latest version when someone else changed the template first', async () => {
    const { templates } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}`)
    await screen.findByRole('heading', { name: 'Technical Screening' })
    templates.set(ACTIVE, template({ name: 'Renamed screening', version: 4 }))

    await user.click(screen.getByRole('button', { name: 'Archive' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Archive' }))
    expect(await screen.findByText(/Someone else changed this item/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByRole('heading', { name: 'Renamed screening' })).toBeInTheDocument()
  })

  test('lists the rules an active template no longer meets, without offering activation', async () => {
    const { templates } = backend()
    const duplicate = 'the question Twin belongs to a competency that is not in the template'
    templates.set(ACTIVE, template({ engineeringRole: { ...DEVELOPER, active: false }, activationIssues: ['the engineering role Senior Software Developer is inactive', duplicate, duplicate] }))
    renderApp(`/interview-templates/${ACTIVE}`)

    expect(await screen.findByText('The template no longer meets every rule for activation:')).toBeInTheDocument()
    expect(screen.getAllByRole('listitem').map((item) => item.textContent)).toEqual(
      expect.arrayContaining(['The engineering role Senior Software Developer is inactive.']),
    )
    expect(screen.getAllByText('The question Twin belongs to a competency that is not in the template.')).toHaveLength(2)
    expect(screen.getByText('(inactive)')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Activate' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Archive' })).toBeEnabled()
  })

  test('archives a draft', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interview-templates/${DRAFT}`)

    await user.click(await screen.findByRole('button', { name: 'Archive' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Archive' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template has been archived.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ARCHIVED', version: 1 })
    expect(screen.queryByText(/can be activated when these are resolved/)).not.toBeInTheDocument()
  })

  test('shows why the backend refused to archive', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH' ? problemResponse(409, 'A template cannot change from ACTIVE to ARCHIVED.') : undefined,
    )
    const { user } = renderApp(`/interview-templates/${ACTIVE}`)

    await user.click(await screen.findByRole('button', { name: 'Archive' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Archive' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A template cannot change from ACTIVE to ARCHIVED.')
    expect(screen.getByText('Active', { selector: 'dd *' })).toBeInTheDocument()
  })

  test('says when the template does not exist', async () => {
    backend()
    renderApp('/interview-templates/404')

    expect(await screen.findByRole('alert')).toHaveTextContent('The interview template was not found.')
  })
})

describe('creating an interview template', () => {
  test('creates a draft with the role default duration and opens it', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interview-templates/new')

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(within(role).getAllByRole('option').map((option) => option.textContent)).toEqual([
      'Choose an engineering role',
      'Software Architect (Lead)',
      'Senior Software Developer (Senior)',
    ])
    await user.type(screen.getByLabelText(/^Name/), '  Architecture deep dive ')
    await user.selectOptions(role, 'Software Architect (Lead)')
    expect(screen.getByLabelText(/^Interview duration/)).toHaveAccessibleDescription(/Leave empty to use the role's default \(120 minutes\)\./)
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('heading', { name: 'Architecture deep dive' })).toBeInTheDocument()
    expect(requests('POST')[0].body).toEqual({
      name: 'Architecture deep dive',
      description: null,
      engineeringRoleId: ARCHITECT.id,
      durationMinutes: null,
    })
    expect(screen.getByRole('status')).toHaveTextContent(
      'The template has been created as a draft with the competencies of Software Architect. Add questions to activate it.',
    )
    expect(screen.getByText('120 minutes')).toBeInTheDocument()
  })

  test('sends the given duration and description', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interview-templates/new')

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.type(screen.getByLabelText(/^Name/), 'Quick screening')
    await user.type(screen.getByLabelText(/^Description/), 'First call')
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'Senior Software Developer (Senior)')
    await user.type(screen.getByLabelText(/^Interview duration/), '45')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    await screen.findByRole('heading', { name: 'Quick screening' })
    expect(requests('POST')[0].body).toEqual({
      name: 'Quick screening',
      description: 'First call',
      engineeringRoleId: DEVELOPER.id,
      durationMinutes: 45,
    })
  })

  test('checks the fields before sending', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interview-templates/new')

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.type(screen.getByLabelText(/^Interview duration/), '10')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(screen.getByLabelText(/^Name/)).toHaveAccessibleDescription(/Enter a name\./)
    expect(screen.getByLabelText('Engineering role')).toHaveAccessibleDescription(/Choose an engineering role\./)
    expect(screen.getByLabelText(/^Interview duration/)).toHaveAccessibleDescription(/Enter a whole number of minutes from 15 to 480\./)
    await user.type(screen.getByLabelText(/^Name/), 'N'.repeat(101))
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Name/)).toHaveAccessibleDescription(/Use at most 100 characters\./)
    expect(requests('POST')).toHaveLength(0)
  })

  test("shows the backend's field errors and conflicts", async () => {
    let answer = problemResponse(400, 'The request contains invalid data.', [{ field: 'name', message: 'must not be blank' }])
    backend(['TECHNICAL_ADMIN'], (request) => (request.method === 'POST' ? answer : undefined))
    const { user } = renderApp('/interview-templates/new')

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.type(screen.getByLabelText(/^Name/), 'Technical Screening')
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'Senior Software Developer (Senior)')
    await user.click(screen.getByRole('button', { name: 'Create' }))
    await waitFor(() => expect(screen.getByLabelText(/^Name/)).toHaveAccessibleDescription(/must not be blank/))

    answer = problemResponse(409, 'A template named Technical Screening is already in use.')
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('A template named Technical Screening is already in use.')
  })

  test('asks before discarding changes', async () => {
    backend()
    const { user } = renderApp('/interview-templates/new')

    await user.type(await screen.findByLabelText(/^Name/), 'Draft name')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Discard changes' }))

    expect(await screen.findByRole('heading', { name: 'Interview templates' })).toBeInTheDocument()
  })
})

describe('editing an interview template', () => {
  test('saves the changed fields with the version and explains a role change', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/edit`)

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(screen.getByLabelText(/^Name/)).toHaveValue('Technical Screening')
    expect(role).toHaveAccessibleDescription(/Changing the role keeps the template's competencies and questions as they are\./)
    await user.selectOptions(role, 'Software Architect (Lead)')
    await user.clear(screen.getByLabelText(/^Interview duration/))
    await user.type(screen.getByLabelText(/^Interview duration/), '60')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template has been saved.'))
    expect(requests('PUT')[0].body).toEqual({
      name: 'Technical Screening',
      description: 'Initial technical assessment',
      engineeringRoleId: ARCHITECT.id,
      durationMinutes: 60,
      version: 3,
    })
    expect(screen.getByRole('link', { name: 'Software Architect' })).toBeInTheDocument()
  })

  test.each(['', '481', '30.5'])('requires a duration from 15 to 480 minutes, not %j', async (value) => {
    const { requests } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/edit`)

    await user.clear(await screen.findByLabelText(/^Interview duration/))
    if (value) {
      await user.type(screen.getByLabelText(/^Interview duration/), value)
    }
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(screen.getByLabelText(/^Interview duration/)).toHaveAccessibleDescription(/Enter a whole number of minutes from 15 to 480\./)
    expect(requests('PUT')).toHaveLength(0)
  })

  test('keeps an inactive role until another one is chosen', async () => {
    const { templates } = backend()
    templates.set(ACTIVE, template({ engineeringRole: RETIRED }))
    renderApp(`/interview-templates/${ACTIVE}/edit`)

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(role).toHaveDisplayValue('Retired role (inactive)')
    expect(role).toHaveAccessibleDescription(/once you save the template with another role, you cannot choose it again\./)
  })

  test('saves a template that keeps its inactive role', async () => {
    const { templates, requests } = backend()
    templates.set(ACTIVE, template({ engineeringRole: RETIRED }))
    const { user } = renderApp(`/interview-templates/${ACTIVE}/edit`)

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.type(screen.getByLabelText(/^Name/), ' v2')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The interview template has been saved.'))
    expect(requests('PUT')[0].body).toMatchObject({ name: 'Technical Screening v2', engineeringRoleId: RETIRED.id, durationMinutes: 30 })
  })

  test('asks before discarding changes, and leaves at once without changes', async () => {
    backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/edit`)

    await user.click(await screen.findByRole('button', { name: 'Cancel' }))
    expect(await screen.findByRole('heading', { name: 'Technical Screening' })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Edit details' }))
    await user.type(await screen.findByLabelText(/^Name/), ' changed')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(screen.getByLabelText(/^Name/)).toHaveValue('Technical Screening changed')

    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Discard changes' }))
    expect(await screen.findByRole('heading', { name: 'Technical Screening' })).toBeInTheDocument()
  })

  test('says when the template does not exist', async () => {
    backend()
    renderApp('/interview-templates/404/edit')

    expect(await screen.findByRole('alert')).toHaveTextContent('The interview template was not found.')
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  })

  test('offers the latest version after a conflict and starts again with it', async () => {
    const { templates } = backend()
    const { user } = renderApp(`/interview-templates/${ACTIVE}/edit`)

    await user.type(await screen.findByLabelText(/^Description/), ' and more')
    templates.set(ACTIVE, template({ name: 'Theirs', version: 4 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText(/^Name/)).toHaveValue('Theirs'))
    expect(screen.getByLabelText(/^Description/)).toHaveValue('Initial technical assessment')
  })

  test('does not offer a form for an archived template', async () => {
    backend()
    renderApp(`/interview-templates/${ARCHIVED}/edit`)

    expect(await screen.findByText(/Old screening is archived and cannot be changed\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to the template' })).toHaveAttribute('href', `/interview-templates/${ARCHIVED}`)
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  })
})
