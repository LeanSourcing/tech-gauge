import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import type { Location } from 'react-router'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, seniorityLevel, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { SeniorityLevel } from '../types'

const ID = 161
const PATH = /^\/api\/v1\/seniority-levels(?:\/([^/]+))?(\/status)?$/

/**
 * A small in-memory backend for seniority levels with the backend's version rules. `override` answers a request
 * instead, when it returns a response.
 */
function backend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  override: (request: RecordedRequest) => Response | Promise<Response> | undefined = () => undefined,
) {
  const levels = new Map<number, SeniorityLevel>([[ID, seniorityLevel()]])
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    const [, rawId, status] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    const body = request.body as Record<string, unknown>
    const level = id ? levels.get(id) : undefined
    if (request.method === 'GET') {
      return id ? (level ? jsonResponse(200, level) : problemResponse(404, 'Not found.')) : jsonResponse(200, page([...levels.values()]))
    }
    if (request.method === 'POST') {
      if ([...levels.values()].some((existing) => existing.code === body.code)) {
        return problemResponse(409, `A seniority level with code ${String(body.code)} already exists.`)
      }
      const created = { ...seniorityLevel(), ...body, id: 999, active: true, version: 0 } as SeniorityLevel
      levels.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!level) {
      return problemResponse(404, 'Not found.')
    }
    if (body.version !== level.version) {
      return staleVersionResponse()
    }
    const changes = status ? { active: body.active as boolean } : { name: body.name, description: body.description, displayOrder: body.displayOrder }
    const updated = { ...level, ...changes, version: level.version + 1 } as SeniorityLevel
    levels.set(level.id, updated)
    return jsonResponse(200, updated)
  })
  const writes = () => stub.requests.filter((request) => request.method !== 'GET' && PATH.test(request.path))
  const reads = () => stub.requests.filter((request) => request.method === 'GET' && PATH.test(request.path)).length
  return { levels, writes, reads }
}

describe('creating a seniority level', () => {
  test('the administrator creates a level from the list and sees it', async () => {
    const { writes } = backend()
    const { user } = renderApp('/seniority-levels')

    await user.click(await screen.findByRole('link', { name: 'New seniority level' }))
    expect(await screen.findByRole('heading', { name: 'New seniority level' })).toHaveFocus()
    await user.type(screen.getByLabelText(/^Code/), 'STAFF')
    await user.type(screen.getByLabelText('Name'), ' Staff ')
    await user.type(screen.getByLabelText(/^Display order/), '5')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('heading', { name: 'Staff' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The seniority level has been created.')
    expect(writes()[0].body).toEqual({ code: 'STAFF', name: 'Staff', description: null, displayOrder: 5 })
  })

  test('shows the confirmation once, not again after a reload of the page', async () => {
    backend()
    const locations: Location[] = []
    const { user } = renderApp('/seniority-levels/new', { onLocation: (location) => locations.push(location) })

    await user.type(await screen.findByLabelText(/^Code/), 'STAFF')
    await user.type(screen.getByLabelText('Name'), 'Staff')
    await user.type(screen.getByLabelText(/^Display order/), '5')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The seniority level has been created.'))
    await waitFor(() => expect(locations.at(-1)?.state).toBeNull())
    expect(locations.at(-1)?.pathname).toBe('/seniority-levels/999')
    expect(screen.getByRole('status')).toHaveTextContent('The seniority level has been created.')
  })

  test('checks the lengths and the display order', async () => {
    const { writes } = backend()
    const { user } = renderApp('/seniority-levels/new')

    await user.click(await screen.findByLabelText(/^Code/))
    await user.paste(`A${'B'.repeat(50)}`)
    await user.click(screen.getByLabelText('Name'))
    await user.paste('n'.repeat(101))
    await user.click(screen.getByLabelText('Description (optional)'))
    await user.paste('d'.repeat(2001))
    for (const value of ['-1', '1.5', '2147483648']) {
      await user.clear(screen.getByLabelText(/^Display order/))
      await user.type(screen.getByLabelText(/^Display order/), value)
      await user.click(screen.getByRole('button', { name: 'Create' }))
      expect(screen.getByLabelText(/^Display order/)).toHaveAccessibleDescription(/Enter a whole number from 0 to 2147483647\./)
    }

    expect(screen.getByLabelText(/^Code/)).toHaveAccessibleDescription(/Use at most 50 characters\./)
    expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('Use at most 100 characters.')
    expect(screen.getByLabelText('Description (optional)')).toHaveAccessibleDescription('Use at most 2000 characters.')
    expect(writes()).toHaveLength(0)
  })

  test('checks the values before calling the server', async () => {
    const { writes } = backend()
    const { user } = renderApp('/seniority-levels/new')

    await user.click(await screen.findByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Code/)).toHaveAccessibleDescription(/Enter a code\./)
    expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('Enter a name.')
    expect(screen.getByLabelText(/^Display order/)).toHaveAccessibleDescription(/Enter a whole number from 0 to 2147483647\./)

    await user.type(screen.getByLabelText(/^Code/), 'staff')
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Code/)).toHaveAccessibleDescription(/Start with an uppercase letter/)
    expect(writes()).toHaveLength(0)
  })

  test('shows a duplicate code and keeps the values', async () => {
    backend()
    const { user } = renderApp('/seniority-levels/new')

    await user.type(await screen.findByLabelText(/^Code/), 'SENIOR')
    await user.type(screen.getByLabelText('Name'), 'Senior again')
    await user.type(screen.getByLabelText(/^Display order/), '3')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A seniority level with code SENIOR already exists.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Name')).toHaveValue('Senior again')
  })

  test('shows the field errors of the server next to the fields', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'The request contains invalid data.', [{ field: 'name', message: 'must contain visible characters' }])
        : undefined,
    )
    const { user } = renderApp('/seniority-levels/new')

    await user.type(await screen.findByLabelText(/^Code/), 'STAFF')
    await user.type(screen.getByLabelText('Name'), 'Staff')
    await user.type(screen.getByLabelText(/^Display order/), '5')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    await waitFor(() => expect(screen.getByLabelText('Name')).toHaveAccessibleDescription('must contain visible characters'))
    expect(screen.getByLabelText('Name')).toHaveAttribute('aria-invalid', 'true')
  })
})

describe('editing a seniority level', () => {
  test('the administrator edits a level from its details', async () => {
    const { writes } = backend()
    const { user } = renderApp('/seniority-levels')

    await user.click(await screen.findByRole('link', { name: 'Senior' }))
    await user.click(await screen.findByRole('link', { name: 'Edit' }))
    expect(await screen.findByLabelText('Name')).toHaveValue('Senior')
    expect(screen.queryByLabelText(/^Code/)).not.toBeInTheDocument()
    expect(screen.getByText('SENIOR')).toBeInTheDocument()
    await user.clear(screen.getByLabelText('Name'))
    await user.type(screen.getByLabelText('Name'), 'Senior engineer')
    await user.clear(screen.getByLabelText('Description (optional)'))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('heading', { name: 'Senior engineer' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The seniority level has been saved.')
    expect(screen.getByText('No description')).toBeInTheDocument()
    expect(writes()[0].body).toEqual({ name: 'Senior engineer', description: null, displayOrder: 3, version: 0 })
  })

  test('after someone else saved first, offers the latest version and saves on top of it', async () => {
    const { levels, writes } = backend()
    const { user } = renderApp(`/seniority-levels/${ID}/edit`)

    await user.clear(await screen.findByLabelText('Name'))
    await user.type(screen.getByLabelText('Name'), 'Mine')
    levels.set(ID, seniorityLevel({ name: 'Theirs', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))
    await waitFor(() => expect(screen.getByLabelText('Name')).toHaveValue('Theirs'))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('heading', { name: 'Theirs' })).toBeInTheDocument()
    expect(writes().at(-1)?.body).toMatchObject({ version: 1 })
  })

  test('shows a failure to load the latest version, and tries again on request', async () => {
    let failing = false
    const { levels } = backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.method === 'GET' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp(`/seniority-levels/${ID}/edit`)

    await user.clear(await screen.findByLabelText('Name'))
    await user.type(screen.getByLabelText('Name'), 'Mine')
    levels.set(ID, seniorityLevel({ name: 'Theirs', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    failing = true
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByText('Something went wrong on the server. Try again later.')).toBeInTheDocument()
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    await waitFor(() => expect(screen.getByLabelText('Name')).toHaveValue('Theirs'))
  })

  test('says when the level does not exist', async () => {
    backend()

    renderApp('/seniority-levels/12345/edit')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
    expect(screen.queryByLabelText('Name')).not.toBeInTheDocument()
  })

  test('Cancel returns to the details without saving', async () => {
    const { writes } = backend()
    const { user } = renderApp(`/seniority-levels/${ID}/edit`)

    await user.click(await screen.findByRole('button', { name: 'Cancel' }))

    expect(await screen.findByRole('heading', { name: 'Senior' })).toBeInTheDocument()
    expect(writes()).toHaveLength(0)
  })
})

describe('changing the status', () => {
  test('deactivation asks first and can be cancelled', async () => {
    const { writes } = backend()
    const { user } = renderApp(`/seniority-levels/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
    const dialog = screen.getByRole('dialog', { name: 'Deactivate this seniority level?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Deactivate' })).toHaveFocus()
    expect(writes()).toHaveLength(0)
  })

  test('deactivates after confirmation and activates directly', async () => {
    const { writes, reads } = backend()
    const { user } = renderApp(`/seniority-levels/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))
    expect(await screen.findByRole('button', { name: 'Activate' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The seniority level has been deactivated.')
    expect(screen.getByText('Inactive')).toBeInTheDocument()
    // The page shows the level returned by the change; loading it again could show the old status meanwhile
    expect(reads()).toBe(1)

    await user.click(screen.getByRole('button', { name: 'Activate' }))
    expect(await screen.findByRole('button', { name: 'Deactivate' })).toBeInTheDocument()
    expect(writes().map((request) => request.body)).toEqual([
      { active: false, version: 0 },
      { active: true, version: 1 },
    ])
  })

  test('shows other failures without offering the latest version', async () => {
    const { levels } = backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp(`/seniority-levels/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
    expect(screen.getByText('Active')).toBeInTheDocument()
    expect(levels.get(ID)?.active).toBe(true)
  })

  test('the dialog cannot be closed while the change runs', async () => {
    let finish: (response: Response) => void = () => {}
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH'
        ? new Promise<Response>((resolve) => {
            finish = resolve
          })
        : undefined,
    )
    const { user } = renderApp(`/seniority-levels/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
    const dialog = screen.getByRole('dialog')
    await user.click(within(dialog).getByRole('button', { name: 'Deactivate' }))
    expect(within(dialog).getByRole('button', { name: 'Cancel' })).toBeDisabled()
    expect(within(dialog).getByRole('button', { name: 'Deactivate' })).toBeDisabled()
    fireEvent(dialog, new Event('cancel', { cancelable: true }))
    expect(screen.getByRole('dialog')).toBeInTheDocument()

    finish(jsonResponse(200, seniorityLevel({ active: false, version: 1 })))
    expect(await screen.findByRole('button', { name: 'Activate' })).toBeInTheDocument()
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
  })

  test('says when the level does not exist, and tries again on request', async () => {
    backend()
    const { user } = renderApp('/seniority-levels/12345')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
  })

  test('after someone else changed the level, offers the latest version', async () => {
    const { levels } = backend()
    const { user } = renderApp(`/seniority-levels/${ID}`)

    await screen.findByRole('button', { name: 'Deactivate' })
    levels.set(ID, seniorityLevel({ active: false, version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))
    expect(await screen.findByRole('button', { name: 'Activate' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('other roles', () => {
  test('see the levels without administrator actions', async () => {
    backend(['HR', 'INTERVIEWER'])
    const { user } = renderApp('/seniority-levels')

    await user.click(await screen.findByRole('link', { name: 'Senior' }))

    expect(await screen.findByRole('heading', { name: 'Senior' })).toBeInTheDocument()
    expect(screen.getByText('Works independently')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument()
  })

  test('have no "new" link and get the no-access page for the forms', async () => {
    backend(['HIRING_MANAGER'])

    const { unmount } = renderApp('/seniority-levels')
    await screen.findByRole('link', { name: 'Senior' })
    expect(screen.queryByRole('link', { name: 'New seniority level' })).not.toBeInTheDocument()
    unmount()

    for (const path of ['/seniority-levels/new', `/seniority-levels/${ID}/edit`]) {
      const view = renderApp(path)
      expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
      view.unmount()
    }
  })
})
