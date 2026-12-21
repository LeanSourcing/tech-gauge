import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { Candidate, CandidateSummary, EngineeringRoleReference } from '../types'

const MARIA = 701
const EMMA = 702
const DEVELOPER: EngineeringRoleReference = { id: 301, name: 'Senior Software Developer', seniorityLevelId: 161, defaultDurationMinutes: 90, active: true }
const ARCHITECT: EngineeringRoleReference = { id: 302, name: 'Software Architect', seniorityLevelId: 162, defaultDurationMinutes: 120, active: true }
const RETIRED: EngineeringRoleReference = { id: 303, name: 'Retired role', seniorityLevelId: 161, defaultDurationMinutes: 60, active: false }
const PATH = /^\/api\/v1\/candidates(?:\/([^/]+))?$/

function maria(overrides: Partial<Candidate> = {}): Candidate {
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

function emma(): Candidate {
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
function backend(roles: ApplicationRole[] = ['HR'], override: (request: RecordedRequest) => Response | undefined = () => undefined) {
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
      return jsonResponse(200, page([RETIRED, DEVELOPER, ARCHITECT].sort((a, b) => a.name.localeCompare(b.name))))
    }
    if (!roles.includes('HR')) {
      return problemResponse(403, 'Access denied.')
    }
    const [, rawId] = PATH.exec(request.path) ?? []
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
  const requests = (method: string) => stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  return { candidates, requests }
}

describe('candidate access', () => {
  test.each<ApplicationRole[]>([['HR'], ['HR', 'TECHNICAL_ADMIN']])('is offered to %j', async (...roles) => {
    backend(roles)
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Candidates' })).toHaveAttribute('href', '/candidates')
  })

  test.each<ApplicationRole>(['TECHNICAL_ADMIN', 'INTERVIEWER', 'HIRING_MANAGER'])('is neither offered nor shown to %s', async (role) => {
    const { requests } = backend([role])
    renderApp(`/candidates/${MARIA}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Candidates' })).not.toBeInTheDocument()
    expect(screen.queryByText('Maria Jensen')).not.toBeInTheDocument()
    expect(requests('GET')).toHaveLength(0)
  })
})

describe('candidate list', () => {
  test('shows the candidates with their applications, without contact details or notes, and opens them', async () => {
    backend()
    const { user } = renderApp('/candidates')

    const table = await screen.findByRole('table', { name: 'Candidates, 2 in total' })
    const rows = within(table).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('Emma Clarkeemma.clarke@example.comNone')
    expect(rows[2]).toHaveTextContent('Maria Jensenmaria.jensen@example.comSenior Software Developer In processRetired role (inactive) Rejected')
    expect(screen.queryByText(/\+45/)).not.toBeInTheDocument()
    expect(screen.queryByText(/Referred/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'New candidate' })).toHaveAttribute('href', '/candidates/new')

    await user.click(within(table).getByRole('link', { name: 'Maria Jensen' }))
    expect(await screen.findByRole('heading', { name: 'Maria Jensen' })).toBeInTheDocument()
  })

  test('filters by role and application status, keeps them in the address and ignores invalid values', async () => {
    const { requests } = backend()
    const { user } = renderApp('/candidates?engineeringRoleId=x&applicationStatus=OPEN')

    await screen.findByRole('rowheader', { name: 'Maria Jensen' })
    expect(requests('GET')[0].query.has('engineeringRoleId')).toBe(false)
    expect(requests('GET')[0].query.has('applicationStatus')).toBe(false)
    expect(screen.getByRole('option', { name: 'Retired role (inactive)' })).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Applied for'), 'Retired role (inactive)')
    expect(await screen.findByRole('table', { name: 'Candidates, 1 in total' })).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('engineeringRoleId')).toBe(String(RETIRED.id))
    await user.selectOptions(screen.getByLabelText('Application status'), 'In process')
    expect(await screen.findByText('No candidates match the search.')).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('applicationStatus')).toBe('IN_PROCESS')
    await user.selectOptions(screen.getByLabelText('Applied for'), 'All roles')
    expect(await screen.findByRole('table', { name: 'Candidates, 1 in total' })).toBeInTheDocument()
  })

  test('searches names and emails', async () => {
    const { requests } = backend()
    const { user } = renderApp('/candidates')

    await screen.findByRole('rowheader', { name: 'Maria Jensen' })
    await user.type(screen.getByLabelText('Search names and emails'), 'emma.clarke')
    await user.click(screen.getByRole('button', { name: 'Search' }))

    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(1))
    expect(screen.getByRole('rowheader', { name: 'Emma Clarke' })).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.get('search')).toBe('emma.clarke')
  })

  test('says when there are no candidates yet', async () => {
    backend(['HR'], (request) => (request.path === '/api/v1/candidates' ? jsonResponse(200, page([])) : undefined))
    renderApp('/candidates')

    expect(await screen.findByText('There are no candidates yet.')).toBeInTheDocument()
  })

  test('says when the list cannot be loaded', async () => {
    backend(['HR'], (request) => (request.path === '/api/v1/candidates' ? problemResponse(500, 'Internal details') : undefined))
    renderApp('/candidates')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
  })
})

describe('candidate details', () => {
  test('shows every field and the applications, newest first', async () => {
    backend()
    renderApp(`/candidates/${MARIA}`)

    expect(await screen.findByRole('heading', { name: 'Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByText('maria.jensen@example.com')).toBeInTheDocument()
    expect(screen.getByText('+45 20 12 34 56')).toBeInTheDocument()
    expect(screen.getByText(/Prefers interviews in the morning\./)).toBeInTheDocument()
    const link = screen.getByRole('link', { name: /example\.com\/profiles\/maria-jensen/ })
    expect(link).toHaveAttribute('href', 'https://example.com/profiles/maria-jensen')
    expect(link).toHaveAttribute('target', '_blank')
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
    expect(link).toHaveAccessibleName('https://example.com/profiles/maria-jensen (opens in a new tab)')
    const applications = screen.getByRole('table', { name: 'Applications of Maria Jensen, newest first' })
    const [, newest, older] = within(applications).getAllByRole('row')
    expect(newest).toHaveTextContent(/^Senior Software DeveloperREQ-2026-041.*2026.*In process/)
    expect(newest.querySelector('time[datetime="2026-12-09"]')).toHaveTextContent(/2026/)
    expect(older).toHaveTextContent(/^Retired role \(inactive\)–.*2025.*Rejected/)
    expect(screen.getByRole('link', { name: 'Edit details' })).toHaveAttribute('href', `/candidates/${MARIA}/edit`)
  })

  test.each([
    ['http://example.com/cv', 'http://example.com/cv'],
    ['HTTPS://Example.com/CV', 'HTTPS://Example.com/CV'],
    ['  https://example.com/cv  ', 'https://example.com/cv'],
  ])('links %j to %j', async (reference, href) => {
    const { candidates } = backend()
    candidates.set(MARIA, maria({ profileReference: reference }))
    renderApp(`/candidates/${MARIA}`)

    const link = await screen.findByRole('link', { name: /\(opens in a new tab\)/ })
    expect(link).toHaveAttribute('href', href)
    expect(link).toHaveAttribute('rel', 'noopener noreferrer')
  })

  test.each(['javascript:alert(1)', 'LinkedIn: Maria J.', 'ftp://example.com/cv.pdf'])('shows %j as text, not as a link', async (reference) => {
    const { candidates } = backend()
    candidates.set(MARIA, maria({ profileReference: reference }))
    renderApp(`/candidates/${MARIA}`)

    expect(await screen.findByText(reference)).toBeInTheDocument()
    expect(screen.getByText(reference).closest('a')).toBeNull()
  })

  test('says what is not given and that there are no applications', async () => {
    backend()
    renderApp(`/candidates/${EMMA}`)

    expect(await screen.findByRole('heading', { name: 'Emma Clarke' })).toBeInTheDocument()
    expect(screen.getAllByText('Not given')).toHaveLength(2)
    expect(screen.getByText('No notes')).toBeInTheDocument()
    expect(screen.getByText('Emma Clarke has not applied for a role yet.')).toBeInTheDocument()
  })

  test('says when the candidate does not exist', async () => {
    backend()
    renderApp('/candidates/404')

    expect(await screen.findByRole('alert')).toHaveTextContent('Candidate 404 was not found.')
  })
})

describe('creating a candidate', () => {
  test('sends the trimmed fields, empty optional ones as null, and opens the candidate', async () => {
    const { requests } = backend()
    const { user } = renderApp('/candidates/new')

    await user.type(await screen.findByLabelText('Full name'), '  Ada Lovelace ')
    await user.type(screen.getByLabelText('Email'), ' Ada@Example.com ')
    await user.type(screen.getByLabelText('Phone (optional)'), ' +44 20 7946 0000 ')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('heading', { name: 'Ada Lovelace' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The candidate has been created.')
    expect(requests('POST')[0].body).toEqual({
      fullName: 'Ada Lovelace',
      email: 'Ada@Example.com',
      phone: '+44 20 7946 0000',
      profileReference: null,
      internalNotes: null,
    })
    expect(screen.getByText('ada@example.com')).toBeInTheDocument()
  })

  test('checks the fields before sending', async () => {
    const { requests } = backend()
    const { user } = renderApp('/candidates/new')

    await user.click(await screen.findByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText('Full name')).toHaveAccessibleDescription('Enter the full name.')
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription(/Enter the email address\./)

    await user.type(screen.getByLabelText('Email'), 'josé@example.com')
    await user.type(screen.getByLabelText('Phone (optional)'), 'call me')
    await user.click(screen.getByLabelText('Profile reference (optional)'))
    await user.paste('x'.repeat(501))
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription(/without spaces or accented letters\./)
    expect(screen.getByLabelText('Phone (optional)')).toHaveAccessibleDescription(/Use digits, spaces and the characters \+ \( \) \. \/ - only\./)
    expect(screen.getByLabelText('Profile reference (optional)')).toHaveAccessibleDescription(/Use at most 500 characters\./)
    expect(requests('POST')).toHaveLength(0)
  })

  test("shows the backend's field errors, and a duplicate email on the email field", async () => {
    let answer: Response | undefined = problemResponse(400, 'Invalid request.', [{ field: 'fullName', message: 'must contain visible characters' }])
    backend(['HR'], (request) => (request.method === 'POST' ? answer : undefined))
    const { user } = renderApp('/candidates/new')

    await user.type(await screen.findByLabelText('Full name'), 'Ada Lovelace')
    await user.type(screen.getByLabelText('Email'), 'maria.jensen@example.com')
    await user.click(screen.getByRole('button', { name: 'Create' }))
    await waitFor(() => expect(screen.getByLabelText('Full name')).toHaveAccessibleDescription('must contain visible characters'))

    answer = undefined
    await user.click(screen.getByRole('button', { name: 'Create' }))
    await waitFor(() => expect(screen.getByLabelText('Email')).toHaveAccessibleDescription(/A candidate with this email already exists\./))
    expect(screen.getByLabelText('Full name')).not.toHaveAccessibleDescription(/must contain/)
  })

  test('asks before discarding changes', async () => {
    backend()
    const { user } = renderApp('/candidates/new')

    await user.type(await screen.findByLabelText('Full name'), 'Ada')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Discard changes' }))

    expect(await screen.findByRole('heading', { name: 'Candidates' })).toBeInTheDocument()
  })
})

describe('editing a candidate', () => {
  test('saves the fields with the version, and clears an emptied optional field', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}/edit`)

    expect(await screen.findByLabelText('Full name')).toHaveValue('Maria Jensen')
    expect(screen.getByLabelText('Internal notes (optional)')).toHaveValue('Referred by an employee.\nPrefers interviews in the morning.')
    await user.clear(screen.getByLabelText('Phone (optional)'))
    await user.type(screen.getByLabelText('Full name'), ' Hansen')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('status')).toHaveTextContent('The candidate has been saved.')
    expect(requests('PUT')[0].body).toEqual({
      fullName: 'Maria Jensen Hansen',
      email: 'maria.jensen@example.com',
      phone: null,
      profileReference: 'https://example.com/profiles/maria-jensen',
      internalNotes: 'Referred by an employee.\nPrefers interviews in the morning.',
      version: 2,
    })
    expect(screen.getByRole('heading', { name: 'Maria Jensen Hansen' })).toBeInTheDocument()
    expect(screen.getAllByText('Not given')).toHaveLength(1)
  })

  test("refuses another candidate's email on the email field", async () => {
    backend()
    const { user } = renderApp(`/candidates/${MARIA}/edit`)

    await user.clear(await screen.findByLabelText('Email'))
    await user.type(screen.getByLabelText('Email'), 'emma.clarke@example.com')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByLabelText('Email')).toHaveAccessibleDescription(/A candidate with this email already exists\./))
    expect(screen.queryByText(/Someone else changed this item/)).not.toBeInTheDocument()
  })

  test('offers the latest version after a conflict and starts again with it', async () => {
    const { candidates } = backend()
    const { user } = renderApp(`/candidates/${MARIA}/edit`)

    await user.type(await screen.findByLabelText('Internal notes (optional)'), ' More.')
    candidates.set(MARIA, maria({ fullName: 'Maria Hansen', version: 3 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText('Full name')).toHaveValue('Maria Hansen'))
    expect(screen.getByLabelText('Internal notes (optional)')).toHaveValue('Referred by an employee.\nPrefers interviews in the morning.')
  })

  test('asks before discarding changes, and leaves at once without changes', async () => {
    backend()
    const { user } = renderApp(`/candidates/${MARIA}/edit`)

    await user.click(await screen.findByRole('button', { name: 'Cancel' }))
    expect(await screen.findByRole('heading', { name: 'Maria Jensen' })).toBeInTheDocument()

    await user.click(screen.getByRole('link', { name: 'Edit details' }))
    await user.type(await screen.findByLabelText('Full name'), ' changed')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(within(screen.getByRole('dialog', { name: 'Discard your changes?' })).getByRole('button', { name: 'Discard changes' }))
    expect(await screen.findByRole('heading', { name: 'Maria Jensen' })).toBeInTheDocument()
  })

  test('says when the candidate does not exist', async () => {
    backend()
    renderApp('/candidates/404/edit')

    expect(await screen.findByRole('alert')).toHaveTextContent('Candidate 404 was not found.')
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  })
})
