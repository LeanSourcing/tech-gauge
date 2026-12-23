import { act, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { NavigateFunction } from 'react-router'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { competency, page, question, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { Competency } from '../types'

const ID = 193
const PATH = /^\/api\/v1\/competencies(?:\/([^/]+))?(\/status)?$/

/** The list item never has the evaluation criteria, as in the backend. */
function summary({ evaluationCriteria: _criteria, ...rest }: Competency) {
  return rest
}

/**
 * A small in-memory backend for competencies with the backend's rules for versions, details (administrators only) and
 * names (unique among active competencies). `override` answers a request instead, when it returns a response.
 */
function backend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  override: (request: RecordedRequest) => Response | Promise<Response> | undefined = () => undefined,
) {
  const competencies = new Map<number, Competency>([[ID, competency()]])
  const admin = roles.includes('TECHNICAL_ADMIN')
  const nameTaken = (name: unknown, except?: number) =>
    [...competencies.values()].some((other) => other.active && other.id !== except && other.name.toLowerCase() === String(name).toLowerCase())
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    if (request.path === '/api/v1/questions') {
      // The competency details list the competency's questions; none unless a test answers this request
      return jsonResponse(200, page([]))
    }
    const [, rawId, status] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    if (rawId !== undefined && !/^[0-9]+$/.test(rawId)) {
      // As the backend: an ID that is not a number is a bad request
      return problemResponse(400, 'The request is invalid.', [{ field: 'id', message: 'must be a number' }])
    }
    const body = request.body as Record<string, unknown>
    if (request.method === 'GET' && !id) {
      const category = request.query.get('category')
      const items = [...competencies.values()].filter((item) => !category || item.category === category)
      return jsonResponse(200, page(items.map(summary)))
    }
    if (!admin) {
      return problemResponse(403, 'Access denied.')
    }
    const current = id ? competencies.get(id) : undefined
    if (request.method === 'GET') {
      return current ? jsonResponse(200, current) : problemResponse(404, 'Not found.')
    }
    if (request.method === 'POST') {
      if (nameTaken(body.name)) {
        return problemResponse(409, `An active competency named ${String(body.name)} already exists.`)
      }
      const created = { ...competency(), ...body, id: 999, active: true, version: 0 } as Competency
      competencies.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!current) {
      return problemResponse(404, 'Not found.')
    }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    if (!status && current.active && nameTaken(body.name, current.id)) {
      return problemResponse(409, `An active competency named ${String(body.name)} already exists.`)
    }
    if (status && body.active === true && !current.active && nameTaken(current.name, current.id)) {
      return problemResponse(409, `An active competency named ${current.name} already exists.`)
    }
    const { version: _version, ...changes } = body
    const updated = { ...current, ...changes, version: current.version + 1 } as Competency
    competencies.set(current.id, updated)
    return jsonResponse(200, updated)
  })
  const requests = (method: string) =>
    stub.requests.filter((request) => request.method === method && PATH.test(request.path))
  const questionQueries = () =>
    stub.requests.filter((request) => request.path === '/api/v1/questions').map((request) => request.query)
  return { competencies, requests, questionQueries }
}

describe('competency list', () => {
  test('shows the competencies to every role, without criteria and without details links for non-administrators', async () => {
    const { requests } = backend(['INTERVIEWER'])

    renderApp('/competencies')

    const table = await screen.findByRole('table', { name: 'Competencies, 1 in total' })
    expect(within(table).getAllByRole('row')[1]).toHaveTextContent('Java and JVMBackendLanguage and runtimeActive')
    expect(within(table).queryByRole('link')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'New competency' })).not.toBeInTheDocument()
    expect(screen.queryByText(/garbage collection/)).not.toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Main' })).toHaveTextContent('Competencies')
    expect(requests('GET').map((request) => request.path)).toEqual(['/api/v1/competencies'])
  })

  test('filters by category and keeps the filter in the address', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies?category=NOT_A_CATEGORY')

    await screen.findByRole('rowheader', { name: 'Java and JVM' })
    expect(requests('GET')[0].query.has('category')).toBe(false)
    await user.selectOptions(screen.getByRole('combobox', { name: 'Category' }), 'Cloud and DevOps')

    expect(await screen.findByText('No competencies match the search.')).toBeInTheDocument()
    expect(requests('GET').at(-1)?.query.toString()).toBe('category=CLOUD_DEVOPS&page=0&size=20')
  })
})

describe('competency list filters', () => {
  test('searches and filters by status, and keeps both in the address', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies')

    await user.type(await screen.findByRole('searchbox', { name: 'Search' }), ' java ')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await user.selectOptions(screen.getByRole('combobox', { name: 'Status' }), 'Inactive')

    await waitFor(() => expect(requests('GET').at(-1)?.query.toString()).toBe('search=java&active=false&page=0&size=20'))
    expect(screen.getByRole('searchbox', { name: 'Search' })).toHaveValue('java')
  })
})

describe('creating a competency', () => {
  test('the administrator creates a competency and sees its criteria', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies')

    await user.click(await screen.findByRole('link', { name: 'New competency' }))
    await user.type(await screen.findByLabelText(/^Name/), ' Spring ')
    await user.selectOptions(screen.getByLabelText('Category'), 'Backend')
    await user.type(screen.getByLabelText(/^Evaluation criteria/), 'Knows the bean lifecycle.')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('heading', { name: 'Spring' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The competency has been created.')
    expect(screen.getByText('Knows the bean lifecycle.')).toBeInTheDocument()
    expect(requests('POST')[0].body).toEqual({
      name: 'Spring',
      description: null,
      category: 'BACKEND',
      evaluationCriteria: 'Knows the bean lifecycle.',
    })
  })

  test('checks the values before calling the server', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies/new')

    await user.click(await screen.findByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Name/)).toHaveAccessibleDescription(/Enter a name\./)
    expect(screen.getByLabelText('Category')).toHaveAccessibleDescription('Choose a category.')
    expect(screen.getByLabelText(/^Evaluation criteria/)).toHaveAccessibleDescription(/Enter the evaluation criteria\./)

    await user.click(screen.getByLabelText(/^Evaluation criteria/))
    await user.paste('c'.repeat(4001))
    await user.click(screen.getByRole('button', { name: 'Create' }))
    expect(screen.getByLabelText(/^Evaluation criteria/)).toHaveAccessibleDescription(/Use at most 4000 characters\./)
    expect(requests('POST')).toHaveLength(0)
  })

  test('checks the length of the description', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies/new')

    await user.click(await screen.findByLabelText('Description (optional)'))
    await user.paste('d'.repeat(2001))
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(screen.getByLabelText('Description (optional)')).toHaveAccessibleDescription('Use at most 2000 characters.')
    expect(requests('POST')).toHaveLength(0)
  })

  test('shows the field errors of the server next to the fields', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'The request contains invalid data.', [
            { field: 'evaluationCriteria', message: 'must contain visible characters and no invalid characters' },
          ])
        : undefined,
    )
    const { user } = renderApp('/competencies/new')

    await user.type(await screen.findByLabelText(/^Name/), 'Spring')
    await user.selectOptions(screen.getByLabelText('Category'), 'Backend')
    await user.type(screen.getByLabelText(/^Evaluation criteria/), 'Criteria')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    await waitFor(() =>
      expect(screen.getByLabelText(/^Evaluation criteria/)).toHaveAccessibleDescription(
        /must contain visible characters and no invalid characters/,
      ),
    )
    expect(screen.getByLabelText(/^Evaluation criteria/)).toHaveAttribute('aria-invalid', 'true')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('shows a duplicate name', async () => {
    backend()
    const { user } = renderApp('/competencies/new')

    await user.type(await screen.findByLabelText(/^Name/), 'java and jvm')
    await user.selectOptions(screen.getByLabelText('Category'), 'Backend')
    await user.type(screen.getByLabelText(/^Evaluation criteria/), 'Criteria')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An active competency named java and jvm already exists.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
  })
})

describe('editing a competency', () => {
  test('the administrator edits all fields', async () => {
    const { requests } = backend()
    const { user } = renderApp('/competencies')

    await user.click(await screen.findByRole('link', { name: 'Java and JVM' }))
    await user.click(await screen.findByRole('link', { name: 'Edit' }))
    expect(await screen.findByLabelText(/^Evaluation criteria/)).toHaveValue('Explains garbage collection trade-offs.')
    await user.selectOptions(screen.getByLabelText('Category'), 'Architecture')
    await user.clear(screen.getByLabelText(/^Evaluation criteria/))
    await user.type(screen.getByLabelText(/^Evaluation criteria/), 'New criteria')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The competency has been saved.'))
    expect(screen.getByText('Architecture')).toBeInTheDocument()
    expect(requests('PUT')[0].body).toEqual({
      name: 'Java and JVM',
      description: 'Language and runtime',
      category: 'ARCHITECTURE',
      evaluationCriteria: 'New criteria',
      version: 0,
    })
  })

  test('clears the description', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/competencies/${ID}/edit`)

    await user.clear(await screen.findByLabelText('Description (optional)'))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('No description')).toBeInTheDocument()
    expect(requests('PUT')[0].body).toMatchObject({ description: null })
  })

  test('shows a duplicate name and keeps the values', async () => {
    const { competencies } = backend()
    competencies.set(900, competency({ id: 900, name: 'Spring' }))
    const { user } = renderApp(`/competencies/${ID}/edit`)

    await user.clear(await screen.findByLabelText(/^Name/))
    await user.type(screen.getByLabelText(/^Name/), 'SPRING')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An active competency named SPRING already exists.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
    expect(screen.getByLabelText(/^Name/)).toHaveValue('SPRING')
  })

  test('says when the competency does not exist', async () => {
    backend()

    renderApp('/competencies/12345/edit')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
    expect(screen.queryByLabelText(/^Name/)).not.toBeInTheDocument()
  })

  test('shows a failure to load and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.method === 'GET' && request.path !== '/api/v1/competencies' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp(`/competencies/${ID}/edit`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByLabelText(/^Name/)).toHaveValue('Java and JVM')
  })

  test('after someone else saved first, offers the latest version', async () => {
    const { competencies } = backend()
    const { user } = renderApp(`/competencies/${ID}/edit`)

    await user.type(await screen.findByLabelText(/^Name/), ' (mine)')
    competencies.set(ID, competency({ name: 'Java', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText(/^Name/)).toHaveValue('Java'))
  })
})

describe('changing the status', () => {
  test('deactivates after confirmation', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/competencies/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog', { name: 'Deactivate this competency?' })).getByRole('button', { name: 'Deactivate' }))

    expect(await screen.findByRole('button', { name: 'Activate' })).toBeInTheDocument()
    expect(screen.getByRole('status')).toHaveTextContent('The competency has been deactivated.')
    expect(requests('PATCH')[0].body).toEqual({ active: false, version: 0 })
  })

  test('explains why a competency cannot be activated again', async () => {
    const { competencies } = backend()
    competencies.set(ID, competency({ active: false }))
    competencies.set(900, competency({ id: 900, active: true }))
    const { user } = renderApp(`/competencies/${ID}`)

    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An active competency named Java and JVM already exists.')
    expect(screen.queryByRole('button', { name: 'Load the latest version' })).not.toBeInTheDocument()
    expect(screen.getByText('Inactive')).toBeInTheDocument()
  })
})

describe('competency details', () => {
  test('show the evaluation criteria to the administrator', async () => {
    backend()

    renderApp(`/competencies/${ID}`)

    expect(await screen.findByRole('heading', { name: 'Java and JVM' })).toBeInTheDocument()
    expect(screen.getByText('Explains garbage collection trade-offs.')).toBeInTheDocument()
    expect(screen.getByText('Backend')).toBeInTheDocument()
  })

  test('say when the competency does not exist, and try again on request', async () => {
    backend()
    const { user } = renderApp('/competencies/12345')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
  })

  test('says when the address does not hold a valid ID, without showing a form', async () => {
    const { requests } = backend()
    renderApp('/competencies/abc/edit')

    expect(await screen.findByRole('alert')).toHaveTextContent('The request is invalid.')
    expect(screen.queryByLabelText(/^Name/)).not.toBeInTheDocument()
    expect(requests('GET').some((request) => request.path === '/api/v1/competencies/NaN')).toBe(true)
  })

  test('after someone else changed the competency, a status change offers the latest version', async () => {
    const { competencies } = backend()
    const { user } = renderApp(`/competencies/${ID}`)

    await screen.findByRole('button', { name: 'Deactivate' })
    competencies.set(ID, competency({ active: false, version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Deactivate' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Deactivate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))
    expect(await screen.findByRole('button', { name: 'Activate' })).toBeInTheDocument()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })
})

describe('questions of a competency', () => {
  const questionsOf = (content: ReturnType<typeof question>[], totalElements = content.length) =>
    jsonResponse(200, { ...page(content), totalElements, totalPages: Math.ceil(totalElements / 20) })

  test('lists the questions in every status, each linked to its details, under the competency', async () => {
    const { questionQueries } = backend(['TECHNICAL_ADMIN'], (request) =>
      request.path === '/api/v1/questions'
        ? questionsOf([
            question(),
            question({ id: 250, title: 'Memory leaks', type: 'CODING', difficulty: 'EXPERT', status: 'ARCHIVED' }),
          ])
        : undefined,
    )
    renderApp(`/competencies/${ID}`)

    const section = await screen.findByRole('region', { name: 'Questions' })
    const table = await within(section).findByRole('table', { name: 'Questions of this competency, 2 in total' })
    const rows = within(table).getAllByRole('row')
    expect(rows[1]).toHaveTextContent('Garbage collection')
    expect(rows[1]).toHaveTextContent('Theoretical')
    expect(rows[1]).toHaveTextContent('Senior')
    expect(rows[1]).toHaveTextContent('Draft')
    expect(rows[2]).toHaveTextContent('Memory leaks')
    expect(rows[2]).toHaveTextContent('Archived')
    expect(within(table).getByRole('link', { name: 'Memory leaks' })).toHaveAttribute('href', '/questions/250')
    expect(within(section).queryByRole('link', { name: /View all/ })).not.toBeInTheDocument()
    // Filtered to this competency, first page, every status
    const [query] = questionQueries()
    expect(query.get('competencyId')).toBe(String(ID))
    expect(query.get('page')).toBe('0')
    expect(query.has('status')).toBe(false)
  })

  test('links to the question bank filtered to the competency when there are more questions than one page', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.path === '/api/v1/questions' ? questionsOf([question()], 23) : undefined,
    )
    const { user } = renderApp(`/competencies/${ID}`)

    const section = await screen.findByRole('region', { name: 'Questions' })
    expect(await within(section).findByText(/Showing 1 of 23/)).toBeInTheDocument()
    await user.click(within(section).getByRole('link', { name: 'View all 23 questions' }))
    expect(await screen.findByRole('heading', { name: 'Question bank' })).toBeInTheDocument()
    expect(screen.getByLabelText('Competency')).toHaveValue(String(ID))
  })

  test('says when the competency has no questions', async () => {
    backend()
    renderApp(`/competencies/${ID}`)

    const section = await screen.findByRole('region', { name: 'Questions' })
    expect(await within(section).findByText('No questions use this competency yet.')).toBeInTheDocument()
    expect(within(section).queryByRole('table')).not.toBeInTheDocument()
  })

  test('shows a failure to load the questions and tries again on request, keeping the details', async () => {
    let fail = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.path === '/api/v1/questions' && fail ? problemResponse(500, 'The server failed.') : undefined,
    )
    const { user } = renderApp(`/competencies/${ID}`)

    const section = await screen.findByRole('region', { name: 'Questions' })
    expect(await within(section).findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    expect(screen.getByText('Explains garbage collection trade-offs.')).toBeInTheDocument()
    fail = false
    await user.click(within(section).getByRole('button', { name: 'Try again' }))
    expect(await within(section).findByText('No questions use this competency yet.')).toBeInTheDocument()
    expect(within(section).queryByRole('alert')).not.toBeInTheDocument()
  })

  test('moving to another competency shows neither its details nor its questions from the previous one', async () => {
    const other = 194
    let releaseOther: () => void = () => undefined
    const otherLoaded = new Promise<void>((resolve) => {
      releaseOther = resolve
    })
    const { competencies } = backend(['TECHNICAL_ADMIN'], (request) => {
      if (request.path === '/api/v1/questions') {
        return request.query.get('competencyId') === String(ID)
          ? questionsOf([question()])
          : otherLoaded.then(() => questionsOf([question({ id: 260, title: 'Thread pools' })]))
      }
      if (request.path === `/api/v1/competencies/${other}`) {
        return otherLoaded.then(() => jsonResponse(200, competencies.get(other)))
      }
      return undefined
    })
    competencies.set(other, competency({ id: other, name: 'Concurrency', evaluationCriteria: 'Explains locks.' }))
    let navigate: NavigateFunction = () => undefined
    renderApp(`/competencies/${ID}`, { onNavigate: (value) => (navigate = value) })
    expect(await screen.findByRole('link', { name: 'Garbage collection' })).toBeInTheDocument()

    // As with the browser's back button: the same page, another competency, whose answers are still on their way
    await act(() => navigate(`/competencies/${other}`))

    expect(screen.queryByRole('heading', { name: 'Java and JVM' })).not.toBeInTheDocument()
    expect(screen.queryByText('Explains garbage collection trade-offs.')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Deactivate' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Garbage collection' })).not.toBeInTheDocument()
    releaseOther()
    expect(await screen.findByRole('heading', { name: 'Concurrency' })).toBeInTheDocument()
    const section = await screen.findByRole('region', { name: 'Questions' })
    expect(await within(section).findByRole('link', { name: 'Thread pools' })).toBeInTheDocument()
    expect(within(section).queryByRole('link', { name: 'Garbage collection' })).not.toBeInTheDocument()
  })

  test('are not loaded when the competency cannot be loaded', async () => {
    const { questionQueries } = backend()
    renderApp('/competencies/12345')

    expect(await screen.findByRole('alert')).toHaveTextContent('Not found.')
    expect(screen.queryByRole('region', { name: 'Questions' })).not.toBeInTheDocument()
    expect(questionQueries()).toHaveLength(0)
  })

})

describe('other roles', () => {
  test('get the no-access page for the details and the forms, without loading the details', async () => {
    const { requests } = backend(['HR', 'HIRING_MANAGER'])

    for (const path of [`/competencies/${ID}`, '/competencies/new', `/competencies/${ID}/edit`]) {
      const view = renderApp(path)
      expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
      view.unmount()
    }
    expect(requests('GET')).toHaveLength(0)
  })
})
