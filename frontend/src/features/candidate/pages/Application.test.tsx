import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse } from '../../../test/fetchStub'
import { page } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import { today, type CandidateApplication } from '../types'
import { ARCHITECT, backend, DEVELOPER, maria, MARIA, RETIRED } from './candidateTestBackend'

/** Maria Jensen with a new application for Software Architect besides her open and closed ones. */
function withNewApplication() {
  const architect: CandidateApplication = {
    id: 803,
    engineeringRole: ARCHITECT,
    recruitmentReference: 'REQ-2026-052',
    appliedOn: '2026-12-18',
    status: 'NEW',
    createdAt: '2026-12-18T10:00:00Z',
    updatedAt: '2026-12-18T10:00:00Z',
  }
  return maria({ applications: [architect, ...maria().applications] })
}

function rowOf(role: string): HTMLElement {
  const table = screen.getByRole('table', { name: /^Applications of/ })
  const row = within(table).getByRole('rowheader', { name: new RegExp(`^${role}`) }).closest('tr')
  if (!row) {
    throw new Error(`No row for ${role}`)
  }
  return row
}

describe('application access', () => {
  test.each<ApplicationRole>(['TECHNICAL_ADMIN', 'INTERVIEWER', 'HIRING_MANAGER'])('is not shown to %s', async (role) => {
    const { requests } = backend([role])
    renderApp(`/candidates/${MARIA}/applications/801/edit`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(requests('GET')).toHaveLength(0)
  })
})

describe('adding an application', () => {
  test('offers active roles without an open application, sends today by default and shows the new application', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}`)

    await user.click(await screen.findByRole('link', { name: 'Add application' }))
    expect(await screen.findByRole('heading', { name: 'New application of Maria Jensen' })).toBeInTheDocument()
    const role = screen.getByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(screen.getByRole('option', { name: 'Senior Software Developer (open application)' })).toBeDisabled()
    expect(screen.getByRole('option', { name: 'Software Architect' })).toBeEnabled()
    expect(screen.queryByRole('option', { name: /Retired role/ })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Applied on')).toHaveValue(today())

    await user.selectOptions(role, 'Software Architect')
    await user.type(screen.getByLabelText('Recruitment reference (optional)'), ' REQ-2026-052 ')
    await user.click(screen.getByRole('button', { name: 'Add application' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application has been added.'))
    expect(requests('POST')[0].body).toEqual({ engineeringRoleId: ARCHITECT.id, recruitmentReference: 'REQ-2026-052', appliedOn: today(), version: 2 })
    expect(rowOf('Software Architect')).toHaveTextContent('REQ-2026-052')
    expect(rowOf('Software Architect')).toHaveTextContent('New')
  })

  test('checks the fields before sending', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}/applications/new`)

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    fireEvent.change(screen.getByLabelText('Applied on'), { target: { value: '1999-12-31' } })
    await user.click(screen.getByLabelText('Recruitment reference (optional)'))
    await user.paste('x'.repeat(101))
    await user.click(screen.getByRole('button', { name: 'Add application' }))

    expect(screen.getByLabelText('Engineering role')).toHaveAccessibleDescription(/Choose an engineering role\./)
    expect(screen.getByLabelText('Recruitment reference (optional)')).toHaveAccessibleDescription(/Use at most 100 characters\./)
    expect(screen.getByLabelText('Applied on')).toHaveAccessibleDescription(/Enter a date from .*2000 to today\./)

    fireEvent.change(screen.getByLabelText('Applied on'), { target: { value: '' } })
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    expect(screen.getByLabelText('Applied on')).toHaveAccessibleDescription(/Enter the date of the application\./)
    expect(requests('POST')).toHaveLength(0)
  })

  test("shows the backend's field errors on the fields", async () => {
    // The browser's today can be a day behind the server's: the backend's date check is shown on the field
    backend(['HR'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'Invalid request.', [
            { field: 'appliedOn', message: 'must not be in the future' },
            { field: 'recruitmentReference', message: 'must contain visible characters' },
          ])
        : undefined,
    )
    const { user } = renderApp(`/candidates/${MARIA}/applications/new`)

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'Software Architect')
    await user.type(screen.getByLabelText('Recruitment reference (optional)'), 'REQ')
    await user.click(screen.getByRole('button', { name: 'Add application' }))

    await waitFor(() => expect(screen.getByLabelText('Applied on')).toHaveAccessibleDescription('must not be in the future'))
    expect(screen.getByLabelText('Recruitment reference (optional)')).toHaveAccessibleDescription(/must contain visible characters/)
  })

  test("shows the backend's refusal and offers the latest version after a conflict", async () => {
    let answer: Response | undefined = problemResponse(409, 'The candidate already has an open application for Software Architect.')
    const { candidates } = backend(['HR'], (request) => (request.method === 'POST' ? answer : undefined))
    const { user } = renderApp(`/candidates/${MARIA}/applications/new`)

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    await user.selectOptions(screen.getByLabelText('Engineering role'), 'Software Architect')
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('The candidate already has an open application for Software Architect.')

    answer = staleVersionResponse()
    candidates.set(MARIA, { ...withNewApplication(), version: 3 })
    await user.click(screen.getByRole('button', { name: 'Add application' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))
    await waitFor(() => expect(screen.getByRole('option', { name: 'Software Architect (open application)' })).toBeDisabled())
    expect((screen.getByRole('option', { name: 'Choose an engineering role' }) as HTMLOptionElement).selected).toBe(true)
  })
})

describe('editing an application', () => {
  test('changes the role of a new application and clears its reference', async () => {
    const { candidates, requests } = backend()
    candidates.set(MARIA, withNewApplication())
    const { user } = renderApp(`/candidates/${MARIA}`)

    await user.click(await screen.findByRole('link', { name: 'Edit the application for Software Architect' }))
    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(role).toHaveDisplayValue('Software Architect')
    expect(screen.getByRole('option', { name: 'Senior Software Developer (open application)' })).toBeDisabled()
    expect(screen.getByLabelText('Applied on')).toHaveValue('2026-12-18')
    await user.clear(screen.getByLabelText('Recruitment reference (optional)'))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application has been saved.'))
    expect(requests('PUT')[0].body).toEqual({ engineeringRoleId: ARCHITECT.id, recruitmentReference: null, appliedOn: '2026-12-18', version: 2 })
    expect(rowOf('Software Architect')).toHaveTextContent('Software Architect–')
  })

  test('keeps the role of an application in process', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}/applications/801/edit`)

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(screen.getByLabelText('Applied on')).toHaveValue('2026-12-09'))
    expect(role).toBeDisabled()
    expect(role).toHaveDisplayValue('Senior Software Developer')
    expect(role).toHaveAccessibleDescription('The role can change only while the application is new.')
    fireEvent.change(screen.getByLabelText('Applied on'), { target: { value: '2026-12-08' } })
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application has been saved.'))
    expect(requests('PUT')[0].body).toEqual({ engineeringRoleId: DEVELOPER.id, recruitmentReference: 'REQ-2026-041', appliedOn: '2026-12-08', version: 2 })
  })

  test('keeps an inactive role of a new application until another one is chosen', async () => {
    const { candidates } = backend()
    const retired = { ...withNewApplication().applications[0], id: 804, engineeringRole: RETIRED }
    candidates.set(MARIA, maria({ applications: [retired] }))
    renderApp(`/candidates/${MARIA}/applications/804/edit`)

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(role).toHaveDisplayValue('Retired role (inactive)')
    expect(role).toHaveAccessibleDescription(/once you save another role, you cannot choose it again\./)
  })

  test('saves an application dated after the browser\'s today, which the API allows, without changing the date', async () => {
    const { candidates, requests } = backend()
    const now = new Date()
    const tomorrow = today(new Date(now.getFullYear(), now.getMonth(), now.getDate() + 1))
    const ahead = { ...withNewApplication().applications[0], appliedOn: tomorrow }
    candidates.set(MARIA, maria({ applications: [ahead] }))
    const { user } = renderApp(`/candidates/${MARIA}/applications/803/edit`)

    await waitFor(() => expect(screen.getByLabelText('Engineering role')).toBeEnabled())
    expect(screen.getByLabelText('Applied on')).toHaveAttribute('max', tomorrow)
    await user.type(screen.getByLabelText('Recruitment reference (optional)'), '-B')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application has been saved.'))
    expect(requests('PUT')[0].body).toMatchObject({ appliedOn: tomorrow })
  })

  test('shows a saved role that is not among the listed active roles', async () => {
    const { candidates } = backend(['HR'], (request) =>
      request.path === '/api/v1/engineering-roles' ? jsonResponse(200, { ...page([DEVELOPER]), totalElements: 101 }) : undefined,
    )
    candidates.set(MARIA, withNewApplication())
    renderApp(`/candidates/${MARIA}/applications/803/edit`)

    const role = await screen.findByLabelText('Engineering role')
    await waitFor(() => expect(role).toBeEnabled())
    expect(role).toHaveDisplayValue('Software Architect')
    expect(screen.getByText('Only the first 100 active engineering roles are listed.')).toBeInTheDocument()
  })

  test('does not offer a form for a closed application or an unknown one', async () => {
    backend()
    const { unmount } = renderApp(`/candidates/${MARIA}/applications/802/edit`)

    expect(await screen.findByText(/This application is closed and cannot be changed\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Back to the candidate' })).toHaveAttribute('href', `/candidates/${MARIA}`)
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
    unmount()

    renderApp(`/candidates/${MARIA}/applications/999/edit`)
    expect(await screen.findByRole('alert')).toHaveTextContent('This application was not found for Maria Jensen.')
  })

  test('offers the latest version after a conflict and starts again with it', async () => {
    const { candidates } = backend()
    const { user } = renderApp(`/candidates/${MARIA}/applications/801/edit`)

    await user.type(await screen.findByLabelText('Recruitment reference (optional)'), '-B')
    candidates.set(MARIA, maria({ version: 3 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText('Recruitment reference (optional)')).toHaveValue('REQ-2026-041'))
  })
})

describe('changing the status of an application', () => {
  test('offers only the allowed changes and applies one that keeps the application open at once', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}`)

    await screen.findByRole('heading', { name: 'Maria Jensen' })
    const select = within(rowOf('Senior Software Developer')).getByLabelText('New status for Senior Software Developer')
    expect(within(select).getAllByRole('option').map((option) => option.textContent)).toEqual(['On hold', 'Hired', 'Rejected', 'Withdrawn'])
    expect(within(rowOf('Retired role')).getByText('Closed')).toBeInTheDocument()
    expect(within(rowOf('Retired role')).queryByRole('button')).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Change status of Senior Software Developer' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application for Senior Software Developer is now on hold.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ON_HOLD', version: 2 })
    expect(within(rowOf('Senior Software Developer')).getByText('On hold')).toBeInTheDocument()
    const next = within(rowOf('Senior Software Developer')).getByLabelText('New status for Senior Software Developer')
    expect(within(next).getAllByRole('option').map((option) => option.textContent)).toEqual(['In process', 'Rejected', 'Withdrawn'])

    // The next change sends the new version
    await user.click(screen.getByRole('button', { name: 'Change status of Senior Software Developer' }))
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('is now in process.'))
    expect(requests('PATCH')[1].body).toEqual({ status: 'IN_PROCESS', version: 3 })
  })

  test('asks before a final status, then closes the application', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/candidates/${MARIA}`)

    await screen.findByRole('heading', { name: 'Maria Jensen' })
    await user.selectOptions(screen.getByLabelText('New status for Senior Software Developer'), 'Hired')
    await user.click(screen.getByRole('button', { name: 'Change status of Senior Software Developer' }))
    const dialog = screen.getByRole('dialog', { name: 'Mark the application as hired?' })
    expect(dialog).toHaveTextContent('The application for Senior Software Developer will be closed and cannot be reopened or changed.')
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(requests('PATCH')).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Change status of Senior Software Developer' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Mark as hired' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The application for Senior Software Developer is now hired.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'HIRED', version: 2 })
    expect(within(rowOf('Senior Software Developer')).getByText('Closed')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /^Edit the application/ })).not.toBeInTheDocument()
  })

  test("shows the backend's refusal and offers the latest version after a conflict", async () => {
    let answer: Response | undefined = problemResponse(409, 'An application cannot change from IN_PROCESS to ON_HOLD.')
    const { candidates } = backend(['HR'], (request) => (request.method === 'PATCH' ? answer : undefined))
    const { user } = renderApp(`/candidates/${MARIA}`)

    await user.click(await screen.findByRole('button', { name: 'Change status of Senior Software Developer' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('An application cannot change from IN_PROCESS to ON_HOLD.')
    expect(within(rowOf('Senior Software Developer')).getByText('In process')).toBeInTheDocument()

    answer = staleVersionResponse()
    candidates.set(MARIA, { ...withNewApplication(), version: 3 })
    await user.click(screen.getByRole('button', { name: 'Change status of Senior Software Developer' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))
    expect(await screen.findByRole('button', { name: 'Change status of Software Architect' })).toBeInTheDocument()
  })
})
