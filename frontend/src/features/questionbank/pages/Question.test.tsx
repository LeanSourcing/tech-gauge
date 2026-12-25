import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse, stubFetch, type RecordedRequest } from '../../../test/fetchStub'
import { page, question, tokens } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import type { CompetencyReference, Question, QuestionStatus, QuestionVersion } from '../types'

const QUESTION = 241
const SENIOR = { id: 161, code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true }
const LEAD = { id: 162, code: 'LEAD', name: 'Lead', displayOrder: 4, active: true }
const JUNIOR = { id: 163, code: 'JUNIOR', name: 'Junior', displayOrder: 1, active: false }
const JAVA: CompetencyReference = { id: 193, name: 'Java and JVM', category: 'BACKEND', active: true }
const SQL: CompetencyReference = { id: 194, name: 'Database Design', category: 'DATA', active: false }
const LEADERSHIP: CompetencyReference = { id: 195, name: 'Leadership', category: 'LEADERSHIP', active: true }
const PATH = /^\/api\/v1\/questions(?:\/([^/]+))?(\/status)?$/
const VERSIONS = /^\/api\/v1\/questions\/([^/]+)\/versions(?:\/([^/]+))?$/
const EARLIER_VERSION = 240
const TRANSITIONS: Record<QuestionStatus, QuestionStatus[]> = { DRAFT: ['ACTIVE', 'ARCHIVED'], ACTIVE: ['ARCHIVED'], ARCHIVED: ['ACTIVE'] }

/**
 * An in-memory backend for questions with the backend's rules for versions, status transitions and archived
 * questions. `override` answers a request instead, when it returns a response.
 */
function backend(
  roles: ApplicationRole[] = ['TECHNICAL_ADMIN'],
  override: (request: RecordedRequest) => Response | undefined = () => undefined,
) {
  const questions = new Map<number, Question>([[QUESTION, question()]])
  /** The content versions of each question, oldest first. */
  const versions = new Map<number, QuestionVersion[]>([[QUESTION, [question().currentVersion]]])
  const stub = stubFetch((request) => {
    if (request.path === '/api/v1/auth/refresh') {
      return jsonResponse(200, tokens('token-1', { roles }))
    }
    const answer = override(request)
    if (answer) {
      return answer
    }
    const active = request.query.get('active')
    const matches = (item: { active: boolean }) => active === null || String(item.active) === active
    if (request.path === '/api/v1/seniority-levels') {
      return jsonResponse(200, page([JUNIOR, SENIOR, LEAD].filter(matches)))
    }
    if (request.path === '/api/v1/competencies') {
      return jsonResponse(200, page([SQL, JAVA, LEADERSHIP].filter(matches)))
    }
    if (!roles.includes('TECHNICAL_ADMIN')) {
      return problemResponse(403, 'Access denied.')
    }
    const body = request.body as Record<string, unknown>
    const versionPath = VERSIONS.exec(request.path)
    if (versionPath) {
      const questionId = Number(versionPath[1])
      const versionId = versionPath[2] === undefined ? undefined : Number(versionPath[2])
      const owner = questions.get(questionId)
      const history = versions.get(questionId) ?? []
      if (!owner) {
        return problemResponse(404, 'Not found.')
      }
      if (request.method === 'GET') {
        if (versionId) {
          const found = history.find((item) => item.id === versionId)
          return found ? jsonResponse(200, found) : problemResponse(404, 'The question version was not found.')
        }
        const newestFirst = [...history].reverse().map(({ id: vid, versionNumber, createdAt }) => ({ id: vid, versionNumber, createdAt }))
        return jsonResponse(200, page(newestFirst))
      }
      if (body.version !== owner.version) {
        return staleVersionResponse()
      }
      if (owner.status === 'ARCHIVED') {
        return problemResponse(409, 'An archived question cannot be changed. Reactivate it first.')
      }
      const number = owner.currentVersionNumber + 1
      const created: QuestionVersion = {
        ...(body.content as Omit<QuestionVersion, 'id' | 'versionNumber' | 'createdAt'>),
        id: 700 + number,
        versionNumber: number,
        createdAt: '2026-12-20T12:00:00Z',
      }
      versions.set(questionId, [...history, created])
      const updated = { ...owner, currentVersionNumber: number, currentVersion: created, version: owner.version + 1 }
      questions.set(questionId, updated)
      return jsonResponse(201, updated)
    }
    const [, rawId, status] = PATH.exec(request.path) ?? []
    const id = rawId === undefined ? undefined : Number(rawId)
    const current = id ? questions.get(id) : undefined
    if (request.method === 'GET') {
      if (id) {
        return current ? jsonResponse(200, current) : problemResponse(404, 'Not found.')
      }
      const { currentVersion: _, ...summary } = question()
      return jsonResponse(200, page([...questions.values()].map((item) => ({ ...summary, ...item, currentVersion: undefined }))))
    }
    if (request.method === 'POST') {
      const created = question({ id: 999, title: String(body.title) })
      questions.set(created.id, created)
      return jsonResponse(201, created)
    }
    if (!current) {
      return problemResponse(404, 'Not found.')
    }
    if (body.version !== current.version) {
      return staleVersionResponse()
    }
    if (status) {
      const target = body.status as QuestionStatus
      if (!TRANSITIONS[current.status].includes(target)) {
        return problemResponse(409, `A question cannot change from ${current.status} to ${target}.`)
      }
      const updated = { ...current, status: target, version: current.version + 1 }
      questions.set(current.id, updated)
      return jsonResponse(200, updated)
    }
    if (current.status === 'ARCHIVED') {
      return problemResponse(409, 'An archived question cannot be changed. Reactivate it first.')
    }
    const updated = { ...current, title: String(body.title), version: current.version + 1 }
    questions.set(current.id, updated)
    return jsonResponse(200, updated)
  })
  const requests = (method: string) =>
    stub.requests.filter((request) => request.method === method && request.path.startsWith('/api/v1/questions'))
  return { ...stub, questions, versions, requests }
}

describe('question bank access', () => {
  test('is offered to technical administrators', async () => {
    backend()
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Question bank' })).toHaveAttribute('href', '/questions')
  })

  test.each<ApplicationRole>(['HR', 'INTERVIEWER', 'HIRING_MANAGER'])('is neither offered nor shown to %s', async (role) => {
    const { requests } = backend([role])
    renderApp('/questions/new')

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Question bank' })).not.toBeInTheDocument()
    expect(requests('GET')).toHaveLength(0)
  })
})

describe('question list', () => {
  test('shows the questions without their content', async () => {
    backend()
    renderApp('/questions')

    const row = (await screen.findByRole('link', { name: 'Garbage collection' })).closest('tr') as HTMLElement
    expect(within(row).getAllByRole('cell').map((cell) => cell.textContent)).toEqual([
      'Java and JVM',
      'Theoretical',
      'Advanced',
      'Senior',
      'gc, jvm',
      'Draft',
      '1',
    ])
    expect(screen.queryByText('Regions with the most garbage first.')).not.toBeInTheDocument()
  })

  test('keeps every filter in the address and sends it', async () => {
    const { requests } = backend()
    const { user } = renderApp('/questions')

    await user.type(await screen.findByRole('searchbox', { name: 'Search titles' }), ' garbage ')
    await user.type(screen.getByRole('searchbox', { name: 'Tag' }), 'GC')
    await user.click(screen.getByRole('button', { name: 'Search' }))
    await waitFor(() => expect(screen.getByRole('option', { name: 'Database Design (inactive)' })).toBeInTheDocument())
    await user.selectOptions(screen.getByRole('combobox', { name: 'Competency' }), 'Java and JVM')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Seniority level' }), 'Junior (inactive)')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Type' }), 'Coding')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Difficulty' }), 'Expert')
    await user.selectOptions(screen.getByRole('combobox', { name: 'Status' }), 'Archived')

    await waitFor(() =>
      expect(requests('GET').at(-1)?.query.toString()).toBe(
        `search=garbage&competencyId=${JAVA.id}&seniorityLevelId=${JUNIOR.id}&type=CODING&difficulty=EXPERT&status=ARCHIVED&tag=GC&page=0&size=20`,
      ),
    )
  })

  test('says when there are no questions yet', async () => {
    const { questions } = backend()
    questions.clear()
    renderApp('/questions')
    expect(await screen.findByText('There are no questions yet.')).toBeInTheDocument()
  })

  test('says when no question matches the filters', async () => {
    const { questions } = backend()
    questions.clear()
    renderApp('/questions?tag=nothing')
    expect(await screen.findByText('No questions match the search.')).toBeInTheDocument()
  })

  test('shows a failure to load the list and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.path === '/api/v1/questions' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp('/questions')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByRole('link', { name: 'Garbage collection' })).toBeInTheDocument()
  })

  test('ignores filter values the backend would reject', async () => {
    const { requests } = backend()
    renderApp('/questions?type=ESSAY&competencyId=java&status=DRAFT')

    await screen.findByRole('link', { name: 'Garbage collection' })
    expect(requests('GET').at(-1)?.query.toString()).toBe('status=DRAFT&page=0&size=20')
  })
})

describe('question details', () => {
  test('shows the metadata, the current content and the rubric', async () => {
    const { questions } = backend()
    questions.set(QUESTION, question({ competency: { ...SQL }, seniorityLevels: [JUNIOR, SENIOR] }))
    renderApp(`/questions/${QUESTION}`)

    expect(await screen.findByRole('heading', { level: 1, name: 'Garbage collection' })).toBeInTheDocument()
    expect(screen.getByText('How does the G1 collector decide what to collect?')).toBeInTheDocument()
    expect(screen.getByText('Regions with the most garbage first.')).toBeInTheDocument()
    expect(screen.getByRole('rowheader', { name: '5' }).closest('tr')).toHaveTextContent('Explains trade-offs.')
    expect(screen.getByText('What about ZGC?')).toBeInTheDocument()
    expect(screen.getByText('No practical scenario.')).toBeInTheDocument()
    expect(screen.getByText(/^Database Design/).closest('dd')).toHaveTextContent('Database Design (Data) (inactive)')
    expect(screen.getByText(/^Junior/).closest('dd')).toHaveTextContent('Junior (inactive), Senior')
    expect(document.querySelector('time[datetime="2026-12-02T10:30:00Z"]')).not.toBeNull()
  })

  test('activates a draft', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/questions/${QUESTION}`)

    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The question is now active and can be used in interview templates.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ACTIVE', version: 0 })
    expect(screen.getByRole('button', { name: 'Archive' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Activate' })).not.toBeInTheDocument()
  })

  test('archives after a confirmation, and an archived question can only be reactivated', async () => {
    const { requests, questions } = backend()
    questions.set(QUESTION, question({ status: 'ACTIVE' }))
    const { user } = renderApp(`/questions/${QUESTION}`)

    await user.click(await screen.findByRole('button', { name: 'Archive' }))
    const dialog = screen.getByRole('dialog', { name: 'Archive this question?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(requests('PATCH')).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Archive' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Archive' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The question has been archived.'))
    expect(requests('PATCH')[0].body).toEqual({ status: 'ARCHIVED', version: 0 })
    expect(screen.queryByRole('link', { name: 'Edit details' })).not.toBeInTheDocument()
    expect(screen.getByText('Archived questions cannot be changed. Reactivate the question to change it.')).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Reactivate' }))
    expect(await screen.findByRole('link', { name: 'Edit details' })).toBeInTheDocument()
  })

  test('after someone else changed the question, a status change offers the latest version', async () => {
    const { questions } = backend()
    const { user } = renderApp(`/questions/${QUESTION}`)

    await screen.findByRole('button', { name: 'Activate' })
    questions.set(QUESTION, question({ status: 'ARCHIVED', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Activate' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByRole('button', { name: 'Reactivate' })).toBeInTheDocument()
  })

  test('shows the reason when the backend refuses a transition', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'PATCH' ? problemResponse(409, 'A question cannot change from ARCHIVED to ACTIVE.') : undefined,
    )
    const { user } = renderApp(`/questions/${QUESTION}`)

    await user.click(await screen.findByRole('button', { name: 'Activate' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('A question cannot change from ARCHIVED to ACTIVE.')
  })
})

/**
 * Puts the text into a field in one step, as a paste. Typing it key by key makes this form's tests take about as long
 * as the 5 second test timeout, so they fail whenever the machine is busy.
 */
async function enter(user: ReturnType<typeof renderApp>['user'], field: HTMLElement, text: string) {
  await user.click(field)
  await user.paste(text)
}

/** Fills every required field of a new question with valid values. */
async function fillRequired(user: ReturnType<typeof renderApp>['user']) {
  await enter(user, await screen.findByLabelText('Title'), '  Garbage collection  ')
  await waitFor(() => expect(screen.getByLabelText('Competency')).toBeEnabled())
  await user.selectOptions(screen.getByLabelText('Competency'), 'Java and JVM (Backend)')
  await user.selectOptions(screen.getByLabelText('Question type'), 'Theoretical')
  await user.selectOptions(screen.getByLabelText('Difficulty'), 'Advanced')
  await enter(user, screen.getByLabelText('Estimated duration (minutes)'), '10')
  await user.click(await screen.findByRole('checkbox', { name: 'Senior' }))
  await enter(user, screen.getByLabelText('Question text'), 'How does G1 work?')
  await enter(user, screen.getByLabelText('Expected answer'), 'Regions.')
  for (const label of ['Score 1 (lowest)', 'Score 2', 'Score 3', 'Score 4', 'Score 5 (highest)']) {
    await enter(user, screen.getByLabelText(label), `${label} answer`)
  }
}

// These tests fill a long form, so they get more time than the default 5 seconds, which a busy machine can exceed.
describe('new question', { timeout: 15_000 }, () => {
  test('creates a draft with every field and opens it', async () => {
    const { requests } = backend()
    const { user } = renderApp('/questions/new')

    await fillRequired(user)
    expect(screen.queryByRole('checkbox', { name: /Junior/ })).not.toBeInTheDocument()
    expect(screen.queryByRole('option', { name: /Database Design/ })).not.toBeInTheDocument()
    await user.click(screen.getByRole('checkbox', { name: 'Lead' }))
    await enter(user, screen.getByLabelText('Tags (optional)'), 'JVM, gc jvm')
    await enter(user, screen.getByLabelText('Practical scenario (optional)'), 'A service pauses.')
    await user.click(screen.getByRole('button', { name: 'Add follow-up question' }))
    await enter(user, screen.getByLabelText('Follow-up question 1'), 'And ZGC?')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The question has been created as a draft, version 1.'))
    expect(requests('POST')[0].body).toEqual({
      title: 'Garbage collection',
      competencyId: JAVA.id,
      type: 'THEORETICAL',
      difficulty: 'ADVANCED',
      estimatedDurationMinutes: 10,
      seniorityLevelIds: [SENIOR.id, LEAD.id],
      tags: ['jvm', 'gc'],
      content: {
        questionText: 'How does G1 work?',
        expectedAnswer: 'Regions.',
        rubric: {
          score1: 'Score 1 (lowest) answer',
          score2: 'Score 2 answer',
          score3: 'Score 3 answer',
          score4: 'Score 4 answer',
          score5: 'Score 5 (highest) answer',
        },
        practicalScenario: 'A service pauses.',
        followUpQuestions: ['And ZGC?'],
      },
    })
  })

  test('checks the fields before calling the server and focuses the first error', async () => {
    const { requests } = backend()
    const { user } = renderApp('/questions/new')

    await screen.findByRole('checkbox', { name: 'Senior' })
    await user.type(screen.getByLabelText('Tags (optional)'), 'c#')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    expect(screen.getByText('Some fields have errors. They are shown next to the fields.')).toHaveAttribute('role', 'alert')
    expect(screen.getByLabelText('Title')).toHaveFocus()
    expect(screen.getByLabelText('Title')).toHaveAccessibleDescription(/Enter a title\.$/)
    expect(screen.getByRole('checkbox', { name: 'Senior' })).toHaveAccessibleDescription(/Choose at least one seniority level\.$/)
    expect(screen.getByLabelText('Tags (optional)')).toHaveAccessibleDescription(/"c#" is not a valid tag/)
    expect(screen.getByLabelText('Score 3')).toHaveAccessibleDescription('Describe an answer that scores 3.')
    expect(requests('POST')).toHaveLength(0)
  })

  test('shows the server errors on nested and indexed fields', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'The request contains invalid data.', [
            { field: 'seniorityLevelIds[0]', message: 'refers to an inactive seniority level' },
            { field: 'tags[1]', message: 'must be words of letters and digits separated by single hyphens' },
            { field: 'content.rubric.score3', message: 'must contain visible characters' },
            { field: 'content.followUpQuestions[1]', message: 'size must be between 0 and 1000' },
          ])
        : undefined,
    )
    const { user } = renderApp('/questions/new')

    await fillRequired(user)
    await user.click(screen.getByRole('button', { name: 'Add follow-up question' }))
    await enter(user, screen.getByLabelText('Follow-up question 1'), 'First')
    await user.click(screen.getByRole('button', { name: 'Add follow-up question' }))
    await enter(user, screen.getByLabelText('Follow-up question 2'), 'Second')
    await user.click(screen.getByRole('button', { name: 'Create' }))

    const senior = screen.getByRole('checkbox', { name: 'Senior' })
    await waitFor(() => expect(senior).toHaveAccessibleDescription(/refers to an inactive seniority level$/))
    expect(senior).toHaveFocus()
    expect(screen.getByLabelText('Tags (optional)')).toHaveAccessibleDescription(/must be words of letters/)
    expect(screen.getByLabelText('Score 3')).toHaveAccessibleDescription('must contain visible characters')
    expect(screen.getByLabelText('Follow-up question 2')).toHaveAccessibleDescription('size must be between 0 and 1000')
    expect(screen.getByLabelText('Follow-up question 1')).not.toHaveAttribute('aria-invalid')
  })

  test('adds, moves and removes follow-up questions, keeping the focus', async () => {
    backend()
    const { user } = renderApp('/questions/new')

    await user.click(await screen.findByRole('button', { name: 'Add follow-up question' }))
    expect(screen.getByLabelText('Follow-up question 1')).toHaveFocus()
    await user.keyboard('First')
    await user.click(screen.getByRole('button', { name: 'Add follow-up question' }))
    await user.keyboard('Second')

    await user.click(screen.getByRole('button', { name: 'Move follow-up question 2 up' }))
    expect(screen.getByLabelText('Follow-up question 1')).toHaveValue('Second')
    expect(screen.getByRole('button', { name: 'Move follow-up question 1 down' })).toHaveFocus()
    expect(screen.getByText('Follow-up question moved to position 1 of 2.')).toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Remove follow-up question 1' }))
    expect(screen.getByLabelText('Follow-up question 1')).toHaveValue('First')
    expect(screen.getByRole('button', { name: 'Add follow-up question' })).toHaveFocus()
  })

  test('allows at most 10 follow-up questions', async () => {
    backend()
    const { user } = renderApp('/questions/new')

    const add = await screen.findByRole('button', { name: 'Add follow-up question' })
    for (let count = 0; count < 10; count += 1) {
      await user.click(add)
    }

    expect(add).toBeDisabled()
    expect(screen.getByText('A question can have at most 10 follow-up questions.')).toBeInTheDocument()
  })

  test('asks before discarding changes, but not when there are none', async () => {
    const locations: string[] = []
    backend()
    const { user } = renderApp('/questions/new', { onLocation: (location) => locations.push(location.pathname) })

    const beforeUnload = () => {
      const event = new Event('beforeunload', { cancelable: true })
      window.dispatchEvent(event)
      return event.defaultPrevented
    }
    await user.type(await screen.findByLabelText('Title'), 'Draft')
    expect(beforeUnload()).toBe(true)
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel' }))
    expect(screen.getByLabelText('Title')).toHaveValue('Draft')

    await user.clear(screen.getByLabelText('Title'))
    expect(beforeUnload()).toBe(false)
    await user.type(screen.getByLabelText('Title'), 'Draft')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Discard changes' }))

    await waitFor(() => expect(locations.at(-1)).toBe('/questions'))
    expect(beforeUnload()).toBe(false)
  })

  test('leaves at once when nothing was changed', async () => {
    const locations: string[] = []
    backend()
    const { user } = renderApp('/questions/new', { onLocation: (location) => locations.push(location.pathname) })

    await user.click(await screen.findByRole('button', { name: 'Cancel' }))

    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    await waitFor(() => expect(locations.at(-1)).toBe('/questions'))
  })

  test('shows a failure to load the competencies and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.path === '/api/v1/competencies' ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp('/questions/new')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    await waitFor(() => expect(screen.getByLabelText('Competency')).toBeEnabled())
  })
})

describe('edit question details', () => {
  test('keeps an inactive competency and level, and saves with the version', async () => {
    const { questions, requests } = backend()
    questions.set(QUESTION, question({ competency: SQL, seniorityLevels: [JUNIOR, SENIOR] }))
    const { user } = renderApp(`/questions/${QUESTION}/edit`)

    const title = await screen.findByLabelText('Title')
    expect(title).toHaveValue('Garbage collection')
    await waitFor(() => expect(screen.getByLabelText('Competency')).toHaveDisplayValue('Database Design (Data, inactive)'))
    expect(screen.getByRole('checkbox', { name: 'Junior (inactive)' })).toBeChecked()
    expect(screen.getByLabelText('Tags (optional)')).toHaveValue('gc, jvm')
    expect(screen.queryByLabelText('Question text')).not.toBeInTheDocument()
    await user.clear(title)
    await user.type(title, 'G1')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The question details have been saved.'))
    expect(requests('PUT')[0].body).toEqual({
      title: 'G1',
      competencyId: SQL.id,
      type: 'THEORETICAL',
      difficulty: 'ADVANCED',
      estimatedDurationMinutes: 10,
      seniorityLevelIds: [JUNIOR.id, SENIOR.id],
      tags: ['gc', 'jvm'],
      version: 0,
    })
  })

  test('after someone else saved first, offers the latest version', async () => {
    const { questions } = backend()
    const { user } = renderApp(`/questions/${QUESTION}/edit`)

    await user.type(await screen.findByLabelText('Title'), ' (mine)')
    questions.set(QUESTION, question({ title: 'Theirs', version: 1 }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText('Title')).toHaveValue('Theirs'))
  })

  test('explains when the question was archived after the form was opened', async () => {
    const { questions } = backend()
    const { user } = renderApp(`/questions/${QUESTION}/edit`)

    await user.type(await screen.findByLabelText('Title'), ' (mine)')
    questions.set(QUESTION, question({ status: 'ARCHIVED' }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An archived question cannot be changed. Reactivate it first.')
  })

  test('offers the own competency and levels when they are not among those loaded, with the levels in display order', async () => {
    const LATER = { id: 169, code: 'PRINCIPAL', name: 'Principal', displayOrder: 2, active: true }
    const RUST: CompetencyReference = { id: 201, name: 'Rust', category: 'BACKEND', active: true }
    const { questions, requests } = backend()
    questions.set(QUESTION, question({ competency: RUST, seniorityLevels: [JUNIOR, LATER] }))
    const { user } = renderApp(`/questions/${QUESTION}/edit`)

    await waitFor(() => expect(screen.getByLabelText('Competency')).toHaveDisplayValue('Rust (Backend)'))
    const group = await screen.findByRole('group', { name: 'Seniority levels' })
    expect(within(group).getAllByRole('checkbox').map((checkbox) => checkbox.closest('label')?.textContent?.trim())).toEqual([
      'Junior (inactive)',
      'Principal',
      'Senior',
      'Lead',
    ])
    expect(screen.queryByText(/The current competency is inactive/)).not.toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(requests('PUT')).toHaveLength(1))
    expect(requests('PUT')[0].body).toMatchObject({ competencyId: RUST.id, seniorityLevelIds: [JUNIOR.id, LATER.id] })
  })

  test('does not offer a form for an archived question', async () => {
    const { questions } = backend()
    questions.set(QUESTION, question({ status: 'ARCHIVED' }))
    renderApp(`/questions/${QUESTION}/edit`)

    expect(await screen.findByText(/is archived and cannot be changed/)).toBeInTheDocument()
    expect(screen.queryByLabelText('Title')).not.toBeInTheDocument()
  })

  test('a removed inactive level is still offered, so that it can be chosen again', async () => {
    const { questions } = backend()
    questions.set(QUESTION, question({ seniorityLevels: [JUNIOR, SENIOR] }))
    const { user } = renderApp(`/questions/${QUESTION}/edit`)

    const junior = await screen.findByRole('checkbox', { name: 'Junior (inactive)' })
    await user.click(junior)
    expect(junior).not.toBeChecked()
    fireEvent.click(junior)
    expect(junior).toBeChecked()
  })
})

/** Version 2 is current; version 1 asked about CMS. */
function withTwoVersions(state: ReturnType<typeof backend>) {
  const first: QuestionVersion = { ...question().currentVersion, id: EARLIER_VERSION, questionText: 'How does CMS work?', createdAt: '2026-11-01T08:00:00Z' }
  const second: QuestionVersion = { ...question().currentVersion, versionNumber: 2 }
  state.versions.set(QUESTION, [first, second])
  state.questions.set(QUESTION, question({ currentVersionNumber: 2, currentVersion: second, version: 3 }))
}

describe('question versions', () => {
  test('a new version starts from the current content and becomes current', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/questions/${QUESTION}`)

    await user.click(await screen.findByRole('link', { name: 'New version' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'New version of Garbage collection' })).toBeInTheDocument()
    expect(screen.getByText(/Saving creates version 2 and makes it current/)).toBeInTheDocument()
    const text = screen.getByLabelText('Question text')
    expect(text).toHaveValue('How does the G1 collector decide what to collect?')
    expect(screen.getByLabelText('Score 5 (highest)')).toHaveValue('Explains trade-offs.')
    expect(screen.getByLabelText('Follow-up question 1')).toHaveValue('What about ZGC?')
    expect(screen.queryByLabelText('Title')).not.toBeInTheDocument()
    await user.clear(text)
    await user.type(text, 'How does ZGC work?')
    await user.click(screen.getByRole('button', { name: 'Save as version 2' }))

    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Version 2 has been saved and is now the current version.'))
    expect(screen.getByText('How does ZGC work?')).toBeInTheDocument()
    expect(requests('POST')[0]).toMatchObject({
      path: `/api/v1/questions/${QUESTION}/versions`,
      body: {
        version: 0,
        content: {
          questionText: 'How does ZGC work?',
          expectedAnswer: 'Regions with the most garbage first.',
          rubric: question().currentVersion.rubric,
          practicalScenario: null,
          followUpQuestions: ['What about ZGC?'],
        },
      },
    })
  })

  test('does not save a version without changes', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/questions/${QUESTION}/versions/new`)

    await user.click(await screen.findByRole('button', { name: 'Save as version 2' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Change the content before saving a new version.')
    expect(requests('POST')).toHaveLength(0)
  })

  test('a change of spaces alone is no change', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/questions/${QUESTION}/versions/new`)

    await user.type(await screen.findByLabelText('Expected answer'), '   ')
    await user.type(screen.getByLabelText('Practical scenario (optional)'), ' ')
    await user.click(screen.getByRole('button', { name: 'Save as version 2' }))

    expect(screen.getByRole('alert')).toHaveTextContent('Change the content before saving a new version.')
    expect(requests('POST')).toHaveLength(0)
  })

  test('explains when the question was archived after the form was opened', async () => {
    const { questions } = backend()
    const { user } = renderApp(`/questions/${QUESTION}/versions/new`)

    await user.type(await screen.findByLabelText('Expected answer'), ' More.')
    questions.set(QUESTION, question({ status: 'ARCHIVED' }))
    await user.click(screen.getByRole('button', { name: 'Save as version 2' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('An archived question cannot be changed. Reactivate it first.')
  })

  test('shows the server errors of the content on their fields', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'The request contains invalid data.', [
            { field: 'content.rubric.score2', message: 'must contain visible characters' },
            { field: 'content.followUpQuestions[0]', message: 'size must be between 0 and 1000' },
          ])
        : undefined,
    )
    const { user } = renderApp(`/questions/${QUESTION}/versions/new`)

    await user.type(await screen.findByLabelText('Expected answer'), ' More.')
    await user.click(screen.getByRole('button', { name: 'Save as version 2' }))

    const score = screen.getByLabelText('Score 2')
    await waitFor(() => expect(score).toHaveAccessibleDescription('must contain visible characters'))
    expect(score).toHaveFocus()
    expect(screen.getByLabelText('Follow-up question 1')).toHaveAccessibleDescription('size must be between 0 and 1000')
  })

  test('after someone else saved first, starts again from the latest content', async () => {
    const state = backend()
    const { user } = renderApp(`/questions/${QUESTION}/versions/new`)

    await user.type(await screen.findByLabelText('Expected answer'), ' Mine.')
    withTwoVersions(state)
    state.questions.set(QUESTION, question({ currentVersionNumber: 2, version: 3, currentVersion: { ...question().currentVersion, versionNumber: 2, expectedAnswer: 'Theirs.' } }))
    await user.click(screen.getByRole('button', { name: 'Save as version 2' }))
    await user.click(await screen.findByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText('Expected answer')).toHaveValue('Theirs.'))
    expect(screen.getByRole('button', { name: 'Save as version 3' })).toBeInTheDocument()
  })

  test('an archived question offers no new version', async () => {
    const { questions } = backend()
    questions.set(QUESTION, question({ status: 'ARCHIVED' }))
    renderApp(`/questions/${QUESTION}`)

    expect(await screen.findByRole('link', { name: 'Version history' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'New version' })).not.toBeInTheDocument()
  })

  test('the new version page of an archived question shows no form', async () => {
    const { questions } = backend()
    questions.set(QUESTION, question({ status: 'ARCHIVED' }))
    renderApp(`/questions/${QUESTION}/versions/new`)

    expect(await screen.findByText(/is archived and cannot be changed/)).toBeInTheDocument()
    expect(screen.queryByLabelText('Question text')).not.toBeInTheDocument()
  })

  test('the history lists the versions newest first and marks the current one', async () => {
    const state = backend()
    withTwoVersions(state)
    const { user } = renderApp(`/questions/${QUESTION}`)

    await user.click(await screen.findByRole('link', { name: 'Version history' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Versions of Garbage collection' })).toBeInTheDocument()
    const rows = within(await screen.findByRole('table')).getAllByRole('row').slice(1)
    expect(rows.map((row) => within(row).getByRole('rowheader').textContent)).toEqual(['Version 2', 'Version 1'])
    expect(within(rows[0]).getAllByRole('cell')[1]).toHaveTextContent('Current')
    expect(within(rows[1]).getAllByRole('cell')[1]).toHaveTextContent('Earlier version')
    expect(rows[1].querySelector('time')).toHaveAttribute('datetime', '2026-11-01T08:00:00Z')
    expect(state.requests('GET').find((request) => request.path.endsWith('/versions'))?.query.toString()).toBe(
      'page=0&size=20&sort=versionNumber&direction=DESC',
    )
  })

  test('an earlier version is shown read-only, and says which version is current', async () => {
    const state = backend()
    withTwoVersions(state)
    const { user } = renderApp(`/questions/${QUESTION}/versions`)

    await user.click(await screen.findByRole('link', { name: 'Version 1' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Garbage collection, version 1' })).toBeInTheDocument()
    expect(screen.getByText('How does CMS work?')).toBeInTheDocument()
    expect(await screen.findByText(/This is an earlier version; the current version is 2\./)).toBeInTheDocument()
    expect(screen.queryByRole('textbox')).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Save|Archive|Activate/ })).not.toBeInTheDocument()
  })

  test('the current version says so', async () => {
    backend()
    renderApp(`/questions/${QUESTION}/versions/242`)

    expect(await screen.findByText(/This is the current version\./)).toBeInTheDocument()
  })

  test('pages through a long history', async () => {
    const { requests } = backend(['TECHNICAL_ADMIN'], (request) => {
      if (!request.path.endsWith('/versions')) {
        return undefined
      }
      const pageNumber = Number(request.query.get('page'))
      const number = pageNumber === 1 ? 1 : 21
      return jsonResponse(200, { ...page([{ id: 800 + number, versionNumber: number, createdAt: '2026-12-01T09:00:00Z' }], pageNumber, 2), totalElements: 21 })
    })
    const { user } = renderApp(`/questions/${QUESTION}/versions`)

    expect(await screen.findByRole('link', { name: 'Version 21' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Next' }))

    expect(await screen.findByRole('link', { name: 'Version 1' })).toBeInTheDocument()
    const history = requests('GET').filter((request) => request.path.endsWith('/versions'))
    expect(history.at(-1)?.query.get('page')).toBe('1')
  })

  test('shows one message when the question does not exist', async () => {
    backend(['TECHNICAL_ADMIN'], (request) =>
      request.path.startsWith(`/api/v1/questions/${QUESTION}`) ? problemResponse(404, 'The question was not found.') : undefined,
    )
    renderApp(`/questions/${QUESTION}/versions`)

    expect(await screen.findByRole('alert')).toHaveTextContent('The question was not found.')
    expect(screen.getAllByRole('alert')).toHaveLength(1)
  })

  test('shows a failure to load the question on a version page and tries again on request', async () => {
    let failing = true
    backend(['TECHNICAL_ADMIN'], (request) =>
      failing && request.path === `/api/v1/questions/${QUESTION}` ? problemResponse(500, 'Internal error') : undefined,
    )
    const { user } = renderApp(`/questions/${QUESTION}/versions/242`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server.')
    expect(screen.getByText('How does the G1 collector decide what to collect?')).toBeInTheDocument()
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByText(/This is the current version\./)).toBeInTheDocument()
    expect(screen.getByRole('heading', { level: 1 })).toHaveTextContent('Garbage collection, version 1')
  })

  test('explains when a version does not exist', async () => {
    backend()
    renderApp(`/questions/${QUESTION}/versions/2457`)

    expect(await screen.findByRole('alert')).toHaveTextContent('The question version was not found.')
  })

  test('the version pages are for technical administrators only', async () => {
    const { requests } = backend(['HR'])
    renderApp(`/questions/${QUESTION}/versions/${EARLIER_VERSION}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(requests('GET')).toHaveLength(0)
  })
})
