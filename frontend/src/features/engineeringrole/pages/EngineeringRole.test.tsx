import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { engineeringRole, page, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { CompetencyReference, EngineeringRole, RoleCompetencyRequest } from '../types'

const ROLE = '00000000-0000-0000-0000-0000000000e1'
const SENIOR = { id: '00000000-0000-0000-0000-0000000000a1', code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true }
const LEAD = { id: '00000000-0000-0000-0000-0000000000a2', code: 'LEAD', name: 'Lead', displayOrder: 4, active: true }
const JAVA: CompetencyReference = { id: '00000000-0000-0000-0000-0000000000c1', name: 'Java and JVM', category: 'BACKEND', active: true }
const SQL: CompetencyReference = { id: '00000000-0000-0000-0000-0000000000c2', name: 'Database Design', category: 'DATA', active: true }
const LEADERSHIP: CompetencyReference = { id: '00000000-0000-0000-0000-0000000000c3', name: 'Leadership', category: 'LEADERSHIP', active: true }
const PATH = /^\/api\/v1\/engineering-roles(?:\/([^/]+))?(\/status|\/competencies)?$/

/** A role with Java (60) and Database Design (25): 85 in total. */
function roleWithCompetencies(overrides: Partial<EngineeringRole> = {}): EngineeringRole {
  return engineeringRole({
    totalWeight: 85,
    competencies: [
      { competency: JAVA, weight: 60, mandatory: true, minimumScore: 3, expectedScore: 4 },
      { competency: { ...SQL, active: false }, weight: 25, mandatory: false, minimumScore: null, expectedScore: 3 },
    ],
    ...overrides,
  })
}

/**
 * An in-memory backend for engineering roles with the backend's rules for versions, activation and the competency
 * set. `override` answers a request instead, when it returns a response.
 */
function backend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  override: (request: RecordedRequest) => Response | undefined = () => undefined,
) {
  const engineeringRoles = new Map<string, EngineeringRole>([[ROLE, roleWithCompetencies()]])
  const levels = [SENIOR, LEAD, { ...LEAD, id: '00000000-0000-0000-0000-0000000000a3', name: 'Junior', active: false }]
  const competencies = [JAVA, { ...SQL, active: false }, LEADERSHIP]
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/seniority-levels') {
      const active = request.query.get('active')
      return jsonResponse(200, page(levels.filter((level) => active === null || String(level.active) === active)))
    }
    if (request.path === '/api/v1/competencies') {
      return jsonResponse(200, page(competencies.filter((item) => item.active)))
    }
    const [, id, sub] = PATH.exec(request.path) ?? []
    const body = request.body as Record<string, unknown>
    const role = id ? engineeringRoles.get(id) : undefined
    if (request.method === 'GET') {
      if (id) {
        return role ? jsonResponse(200, role) : problemResponse(404, 'Not found.')
      }
      const level = request.query.get('seniorityLevelId')
      return jsonResponse(200, page([...engineeringRoles.values()].filter((item) => !level || item.seniorityLevel.id === level)))
    }
    if (!roles.includes('TECHNICAL_ADMIN')) {
      return problemResponse(403, 'Access denied.')
    }
    const levelOf = (levelId: unknown) => levels.find((level) => level.id === levelId) ?? SENIOR
    if (request.method === 'POST') {
      const created = engineeringRole({ ...(body as Partial<EngineeringRole>), id: 'new-role', seniorityLevel: levelOf(body.seniorityLevelId) })
      engineeringRoles.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!role) {
      return problemResponse(404, 'Not found.')
    }
    if (body.version !== role.version) {
      return staleVersionResponse()
    }
    let updated: EngineeringRole
    if (sub === '/status') {
      if (body.active && role.totalWeight !== 100) {
        return problemResponse(409, `A role can be activated only when its competency weights total 100; they total ${role.totalWeight}.`)
      }
      updated = { ...role, active: body.active as boolean }
    } else if (sub === '/competencies') {
      const items = body.competencies as RoleCompetencyRequest[]
      const total = items.reduce((sum, item) => sum + item.weight, 0)
      if (total > 100) {
        return problemResponse(400, 'The request contains invalid data.', [{ field: 'competencies', message: `weights must not total more than 100; they total ${total}` }])
      }
      const known = [...competencies, ...role.competencies.map((item) => item.competency)]
      updated = {
        ...role,
        totalWeight: total,
        competencies: items.map(({ competencyId, ...rest }) => ({ ...rest, competency: known.find((item) => item.id === competencyId) ?? JAVA })),
      }
    } else {
      const { version: _version, seniorityLevelId, ...fields } = body
      updated = { ...role, ...(fields as Partial<EngineeringRole>), seniorityLevel: seniorityLevelId === role.seniorityLevel.id ? role.seniorityLevel : levelOf(seniorityLevelId) }
    }
    updated = { ...updated, version: role.version + 1 }
    engineeringRoles.set(role.id, updated)
    return jsonResponse(200, updated)
  })
  const requests = (method: string) => stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  return { engineeringRoles, requests, all: stub.requests }
}

describe('engineering role list', () => {
  test('every role sees the roles and can open them; only administrators can create', async () => {
    backend(['INTERVIEWER'])
    const { user } = renderApp('/engineering-roles')

    const table = await screen.findByRole('table', { name: 'Engineering roles, 1 in total' })
    expect(within(table).getAllByRole('row')[1]).toHaveTextContent('Senior Backend DeveloperSenior90 minBuilds servicesInactive')
    expect(screen.queryByRole('link', { name: 'New engineering role' })).not.toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Main' })).toHaveTextContent('Engineering roles')

    await user.click(within(table).getByRole('link', { name: 'Senior Backend Developer' }))
    expect(await screen.findByRole('heading', { name: 'Senior Backend Developer' })).toBeInTheDocument()
  })

  test('filters by seniority level and ignores an invalid level in the address', async () => {
    const { requests } = backend()
    const { user } = renderApp('/engineering-roles?seniorityLevelId=not-an-id')

    await screen.findByRole('rowheader', { name: 'Senior Backend Developer' })
    expect(requests('GET')[0].query.has('seniorityLevelId')).toBe(false)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Seniority level' }), 'Lead')

    expect(await screen.findByText('No engineering roles match the search.')).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('seniorityLevelId')).toBe(LEAD.id)
    expect(screen.getByRole('combobox', { name: 'Seniority level' })).toHaveDisplayValue('Lead')
  })
})

describe('engineering role list search', () => {
  test('searches and filters by status, and keeps both in the address', async () => {
    const { requests } = backend()
    const { user } = renderApp('/engineering-roles')

    await user.type(await screen.findByRole('searchbox', { name: 'Search' }), ' backend ')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await user.selectOptions(screen.getByRole('combobox', { name: 'Status' }), 'Active')

    await waitFor(() => expect(requests('GET').at(-1)?.query.toString()).toBe('search=backend&active=true&page=0&size=20'))
  })
})

describe('engineering role details', () => {
  test('show the competencies with their flags to every role, without administrator actions', async () => {
    backend(['HIRING_MANAGER'])

    renderApp(`/engineering-roles/${ROLE}`)

    const table = await screen.findByRole('table', { name: /Competencies of Senior Backend Developer/ })
    const rows = within(table).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('Java and JVMBackend60%Yes34')
    expect(rows[2]).toHaveTextContent('Database Design (inactive)Data25%No–3')
    expect(screen.getByText('Total weight: 85 of 100')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit competencies' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Activate' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument()
  })

  test('activation waits for weights totalling 100', async () => {
    const { engineeringRoles, requests } = backend()
    const { user, unmount } = renderApp(`/engineering-roles/${ROLE}`)

    const activate = await screen.findByRole('button', { name: 'Activate' })
    expect(activate).toBeDisabled()
    expect(activate).toHaveAccessibleDescription('The role can be activated when its competency weights total 100; they total 85.')
    unmount()

    engineeringRoles.set(ROLE, roleWithCompetencies({ totalWeight: 100 }))
    renderApp(`/engineering-roles/${ROLE}`)
    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    expect(await screen.findByRole('status')).toHaveTextContent('The engineering role has been activated.')
    expect(screen.getByRole('button', { name: 'Deactivate' })).toBeInTheDocument()
    expect(requests('PATCH')[0].body).toEqual({ active: true, version: 0 })
  })

  test('shows the backend refusing an activation', async () => {
    const { engineeringRoles } = backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH' ? problemResponse(409, 'An active engineering role named Senior Backend Developer already exists.') : undefined,
    )
    engineeringRoles.set(ROLE, roleWithCompetencies({ totalWeight: 100 }))
    const { user } = renderApp(`/engineering-roles/${ROLE}`)

    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An active engineering role named Senior Backend Developer already exists.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
  })

  test('after someone else changed the role, a status change offers the latest version', async () => {
    const { engineeringRoles } = backend()
    engineeringRoles.set(ROLE, roleWithCompetencies({ active: true, totalWeight: 100 }))
    const { user } = renderApp(`/engineering-roles/${ROLE}`)

    await screen.findByRole('button', { name: 'Deactivate' })
    engineeringRoles.set(ROLE, roleWithCompetencies({ active: false, version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByRole('button', { name: 'Activate' })).toBeDisabled()
  })

  test('says when the role does not exist', async () => {
    backend()

    renderApp('/engineering-roles/no-such-role')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
  })
})

describe('creating and editing a role', () => {
  test('the administrator creates an inactive role with an active seniority level', async () => {
    const { requests } = backend()
    const { user } = renderApp('/engineering-roles')

    await user.click(await screen.findByRole('link', { name: 'New engineering role' }))
    await user.type(await screen.findByLabelText(/^Name/), 'Tech Lead')
    const level = screen.getByLabelText('Seniority level')
    await waitFor(() => expect(level).toBeEnabled())
    expect(within(level).queryByRole('option', { name: 'Junior' })).not.toBeInTheDocument()
    await user.selectOptions(level, 'Lead')
    await user.clear(screen.getByLabelText(/^Default interview duration/))
    await user.type(screen.getByLabelText(/^Default interview duration/), '120')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('heading', { name: 'Tech Lead' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('It is inactive until its competency weights total 100.')
    expect(requests('POST')[0].body).toEqual({ name: 'Tech Lead', description: null, seniorityLevelId: LEAD.id, defaultDurationMinutes: 120 })
  })

  test('checks the values before calling the server', async () => {
    const { requests } = backend()
    const { user } = renderApp('/engineering-roles/new')

    await user.clear(await screen.findByLabelText(/^Default interview duration/))
    await user.type(screen.getByLabelText(/^Default interview duration/), '10')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(screen.getByLabelText(/^Name/)).toHaveAccessibleDescription(/Enter a name\./)
    expect(screen.getByLabelText('Seniority level')).toHaveAccessibleDescription('Choose a seniority level.')
    expect(screen.getByLabelText(/^Default interview duration/)).toHaveAccessibleDescription(/Enter a whole number of minutes from 15 to 480\./)
    await user.clear(screen.getByLabelText(/^Default interview duration/))
    await user.type(screen.getByLabelText(/^Default interview duration/), '481')
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Default interview duration/)).toHaveAccessibleDescription(/from 15 to 480/)
    expect(requests('POST')).toHaveLength(0)
  })

  test('after someone else saved first, offers the latest version', async () => {
    const { engineeringRoles } = backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/edit`)

    await user.type(await screen.findByLabelText(/^Name/), ' (mine)')
    engineeringRoles.set(ROLE, roleWithCompetencies({ name: 'Theirs', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText(/^Name/)).toHaveValue('Theirs'))
  })

  test('shows a failure to load the seniority levels and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.path === '/api/v1/seniority-levels' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp('/engineering-roles/new')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(screen.getByLabelText('Seniority level')).toBeEnabled())
  })

  test('keeps a seniority level that was deactivated after it was selected', async () => {
    const { engineeringRoles, requests } = backend()
    engineeringRoles.set(ROLE, roleWithCompetencies({ seniorityLevel: { ...SENIOR, name: 'Old level', active: false } }))
    const { user } = renderApp(`/engineering-roles/${ROLE}/edit`)

    const level = await screen.findByLabelText('Seniority level')
    expect(level).toHaveDisplayValue('Old level (inactive)')
    expect(level).toHaveAccessibleDescription(/The current level is inactive/)
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('The engineering role has been saved.')
    expect(requests('PUT')[0].body).toMatchObject({ seniorityLevelId: SENIOR.id, version: 0 })
  })
})

describe('competency editor', () => {
  test('adds, orders and configures competencies, then saves the whole set', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}`)

    await user.click(await screen.findByRole('link', { name: 'Edit competencies' }))
    const add = await screen.findByLabelText('Add competency')
    await waitFor(() => expect(add).toBeEnabled())
    expect(within(add).queryByRole('option', { name: /Java and JVM/ })).not.toBeInTheDocument()
    await user.selectOptions(add, 'Leadership (Leadership)')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(screen.getByRole('status')).toHaveTextContent('Leadership added at the end of the list.')

    await user.type(screen.getByLabelText('Weight of Leadership'), '15')
    expect(screen.getByText(/^Total weight: 100 of 100/)).toBeInTheDocument()
    await user.click(screen.getByLabelText('Leadership is mandatory'))
    await user.selectOptions(screen.getByLabelText('Minimum score of Leadership'), '2')
    await user.selectOptions(screen.getByLabelText('Expected score of Leadership'), '3')
    await user.click(screen.getByRole('button', { name: 'Move Leadership up' }))
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(await screen.findByRole('status')).toHaveTextContent('The competencies have been saved.')
    expect(screen.getByText('Total weight: 100 of 100')).toBeInTheDocument()
    expect(requests('PUT')[0].body).toEqual({
      competencies: [
        { competencyId: JAVA.id, weight: 60, mandatory: true, minimumScore: 3, expectedScore: 4 },
        { competencyId: LEADERSHIP.id, weight: 15, mandatory: true, minimumScore: 2, expectedScore: 3 },
        { competencyId: SQL.id, weight: 25, mandatory: false, minimumScore: null, expectedScore: 3 },
      ],
      version: 0,
    })
  })

  test('keeps an inactive competency that is already selected, and cannot add it again once removed', async () => {
    backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    expect(await screen.findByRole('rowheader', { name: /Database Design \(inactive\)/ })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByLabelText('Add competency')).toBeEnabled())
    await user.click(screen.getByRole('button', { name: 'Remove Database Design' }))

    expect(within(screen.getByLabelText('Add competency')).queryByRole('option', { name: /Database Design/ })).not.toBeInTheDocument()
  })

  test('starts empty for a new role', async () => {
    const { engineeringRoles } = backend()
    engineeringRoles.set(ROLE, engineeringRole())

    renderApp(`/engineering-roles/${ROLE}/competencies`)

    expect(await screen.findByText('No competencies yet. Add the first one below.')).toBeInTheDocument()
    expect(screen.getByText('Total weight: 0 of 100')).toBeInTheDocument()
  })

  test('allows at most 50 competencies and keeps the focus after a removal at the limit', async () => {
    const many = Array.from({ length: 51 }, (_, index) => ({
      id: `00000000-0000-0000-0000-${String(index).padStart(12, '0')}`,
      name: `Competency ${index}`,
      category: 'BACKEND' as const,
      active: true,
    }))
    const { engineeringRoles } = backend(['TECHNICAL_ADMIN'], (request) =>
      request.path === '/api/v1/competencies' ? jsonResponse(200, { ...page(many), totalElements: 120 }) : undefined,
    )
    engineeringRoles.set(ROLE, engineeringRole({
      totalWeight: 49,
      competencies: many.slice(0, 49).map((competency) => ({ competency, weight: 1, mandatory: false, minimumScore: null, expectedScore: null })),
    }))
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    const add = await screen.findByLabelText('Add competency')
    expect(await screen.findByText('Only the first 100 active competencies are listed.')).toBeInTheDocument()
    await user.selectOptions(add, 'Competency 49 (Backend)')
    await user.click(screen.getByRole('button', { name: 'Add' }))
    expect(add).toBeDisabled()
    expect(screen.getByText('A role can have at most 50 competencies.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Remove Competency 0' }))
    expect(screen.getByLabelText('Add competency')).toBeEnabled()
    expect(screen.getByLabelText('Add competency')).toHaveFocus()
  })

  test('shows a failure to load the competencies and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.path === '/api/v1/competencies' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(screen.getByLabelText('Add competency')).toBeEnabled())
  })

  test('allows a minimum score only for mandatory competencies', async () => {
    backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    expect(await screen.findByLabelText('Minimum score of Database Design')).toBeDisabled()
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toHaveValue('3')
    await user.click(screen.getByLabelText('Java and JVM is mandatory'))

    expect(screen.getByLabelText('Minimum score of Java and JVM')).toBeDisabled()
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toHaveValue('')
    await user.click(screen.getByLabelText('Java and JVM is mandatory'))
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toBeEnabled()
    expect(screen.getByLabelText('Minimum score of Java and JVM')).toHaveDisplayValue('None')
  })

  test('checks weights, totals and scores before calling the server', async () => {
    const { engineeringRoles, requests } = backend()
    engineeringRoles.set(ROLE, roleWithCompetencies({ active: true, totalWeight: 100, competencies: [
      { competency: JAVA, weight: 75, mandatory: true, minimumScore: 3, expectedScore: 4 },
      { competency: SQL, weight: 25, mandatory: false, minimumScore: null, expectedScore: 3 },
    ] }))
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.clear(await screen.findByLabelText('Weight of Database Design'))
    await user.selectOptions(screen.getByLabelText('Expected score of Java and JVM'), '2')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(screen.getByLabelText('Weight of Database Design')).toHaveAccessibleDescription('Enter a whole number from 1 to 100.')
    expect(screen.getByLabelText('Expected score of Java and JVM')).toHaveAccessibleDescription('Must not be lower than the minimum score.')
    expect(screen.getByLabelText('Expected score of Java and JVM')).toHaveFocus()
    expect(screen.getByText('Some competencies have errors. They are shown in their rows.')).toBeInTheDocument()
    expect(screen.getByText('The role is active, so the weights must total 100; they total 75.')).toBeInTheDocument()

    await user.type(screen.getByLabelText('Weight of Database Design'), '40')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))
    expect(screen.getByText('The weights must not total more than 100; they total 115.')).toBeInTheDocument()
    expect(requests('PUT')).toHaveLength(0)
  })

  test('an inactive role may total less than 100, but never more', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.clear(await screen.findByLabelText('Weight of Java and JVM'))
    await user.type(screen.getByLabelText('Weight of Java and JVM'), '80')
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    expect(screen.getByText('The weights must not total more than 100; they total 105.')).toBeInTheDocument()
    expect(requests('PUT')).toHaveLength(0)
  })

  test('shows the field errors of the server on their rows and focuses the first one', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'The request contains invalid data.', [
            { field: 'competencies[0].weight', message: 'must be at most 100' },
            { field: 'competencies[1].minimumScore', message: 'is allowed only for mandatory competencies' },
            { field: 'competencies[1].expectedScore', message: 'must not be lower than minimumScore' },
            { field: 'competencies', message: 'weights must total 100 for an active role; they total 85' },
          ])
        : undefined,
    )
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.click(await screen.findByRole('button', { name: 'Save competencies' }))

    const weight = await screen.findByLabelText('Weight of Java and JVM')
    await waitFor(() => expect(weight).toHaveAccessibleDescription('must be at most 100'))
    expect(weight).toHaveAttribute('aria-invalid', 'true')
    expect(weight).toHaveFocus()
    expect(screen.getByLabelText('Minimum score of Database Design')).toHaveAccessibleDescription('is allowed only for mandatory competencies')
    expect(screen.getByLabelText('Expected score of Database Design')).toHaveAccessibleDescription('must not be lower than minimumScore')
    expect(screen.getByText('weights must total 100 for an active role; they total 85')).toHaveAttribute('role', 'alert')
  })

  test('shows the errors of the server on the row they belong to', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'The request contains invalid data.', [{ field: 'competencies[0].competencyId', message: 'refers to an inactive competency' }])
        : undefined,
    )
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.click(await screen.findByRole('button', { name: 'Move Database Design up' }))
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))

    const row = (await screen.findByText('refers to an inactive competency')).closest('tr') as HTMLElement
    expect(within(row).getByRole('rowheader')).toHaveTextContent(/^Database Design/)
    expect(screen.getByRole('button', { name: 'Remove Database Design' })).toHaveAccessibleDescription('refers to an inactive competency')
  })

  test('keeps the focus when moving and removing rows', async () => {
    backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.click(await screen.findByRole('button', { name: 'Move Database Design up' }))
    expect(screen.getByRole('button', { name: 'Move Database Design down' })).toHaveFocus()
    expect(screen.getByRole('status')).toHaveTextContent('Database Design moved to position 1 of 2.')

    await user.click(screen.getByRole('button', { name: 'Remove Java and JVM' }))
    expect(screen.queryByLabelText('Weight of Java and JVM')).not.toBeInTheDocument()
    expect(screen.getByLabelText('Add competency')).toHaveFocus()
    expect(screen.getByRole('status')).toHaveTextContent('Java and JVM removed.')
    expect(screen.getByText(/^Total weight: 25 of 100/)).toBeInTheDocument()
  })

  test('after someone else saved first, offers the latest version and starts again from it', async () => {
    const { engineeringRoles } = backend()
    const { user } = renderApp(`/engineering-roles/${ROLE}/competencies`)

    await user.click(await screen.findByRole('button', { name: 'Remove Java and JVM' }))
    engineeringRoles.set(ROLE, roleWithCompetencies({ version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save competencies' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByLabelText('Weight of Java and JVM')).toHaveValue(60)
  })
})

describe('other roles', () => {
  test('get the no-access page for the forms and the editor', async () => {
    const { all } = backend(['HR'])

    for (const path of ['/engineering-roles/new', `/engineering-roles/${ROLE}/edit`, `/engineering-roles/${ROLE}/competencies`]) {
      const view = renderApp(path)
      expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
      view.unmount()
    }
    expect(all.filter((request) => request.path !== '/api/v1/auth/refresh')).toHaveLength(0)
  })
})
