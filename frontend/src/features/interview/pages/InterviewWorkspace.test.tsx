import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse } from '../../../test/fetchStub'
import { page } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import { questionsByCompetency } from '../types'
import { backend, DONE, DRAFTED, DROPPED, OTHERS, STARTED, UPCOMING, workspace } from './workspaceTestBackend'

const LIST = '/api/v1/interviews/assigned-to-me'

async function rowNames() {
  const table = await screen.findByRole('table', { name: /^Your interviews, \d+ in total$/ })
  return within(table)
    .getAllByRole('rowheader')
    .map((cell) => cell.textContent)
}

describe('interviewer access', () => {
  test.each<ApplicationRole[]>([['INTERVIEWER'], ['INTERVIEWER', 'TECHNICAL_ADMIN']])('is offered to %j', async (...roles) => {
    backend(roles)
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'My interviews' })).toHaveAttribute('href', '/my-interviews')
    expect(within(main).queryByRole('link', { name: 'Interviews' })).not.toBeInTheDocument()
  })

  test('gives a user with HR and INTERVIEWER both lists', async () => {
    backend(['HR', 'INTERVIEWER'])
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Interviews' })).toHaveAttribute('href', '/interviews')
    expect(within(main).getByRole('link', { name: 'My interviews' })).toHaveAttribute('href', '/my-interviews')
  })

  test('opens the workspace for a user with HR and INTERVIEWER', async () => {
    backend(['HR', 'INTERVIEWER'])
    renderApp(`/my-interviews/${UPCOMING}`)

    expect(await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByText('Hashing or a counter, a key-value store, caching of hot keys.')).toBeInTheDocument()
  })

  test.each<ApplicationRole>(['HR', 'TECHNICAL_ADMIN', 'HIRING_MANAGER'])('is neither offered nor shown to %s', async (role) => {
    const { requests } = backend([role])
    renderApp(`/my-interviews/${UPCOMING}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'My interviews' })).not.toBeInTheDocument()
    expect(screen.queryByText(/Regions with the most garbage/)).not.toBeInTheDocument()
    expect(requests()).toHaveLength(0)
  })
})

describe('my interviews', () => {
  test('lists the assigned interviews soonest first, without drafts, cancelled or unassigned ones, and opens them', async () => {
    const { requests } = backend()
    const { user } = renderApp('/my-interviews')

    expect(await rowNames()).toEqual(['Maria Jensen, Technical Screening', 'Emma Clarke, Technical Screening', 'Maria Jensen, Senior Developer'])
    const query = requests()[0].query
    expect(query.get('sort')).toBe('scheduledAt')
    expect(query.has('direction')).toBe(false)
    expect(query.has('status')).toBe(false)
    const rows = screen.getAllByRole('row')
    expect(rows[1].querySelector('time[datetime="2026-12-18T09:00:00Z"]')).not.toBeNull()
    expect(rows[1]).toHaveTextContent(/90 minutes.*Maria Jensen.*Senior Software Developer.*Technical Screening.*Jonas Berg.*Ada Lovelace.*Completed/)
    expect(rows[2]).toHaveTextContent(/60 minutes.*Emma Clarke.*Ada Lovelace.*In progress/)
    expect(rows[3]).toHaveTextContent(/Scheduled$/)

    await user.click(within(rows[3]).getByRole('link', { name: 'Maria Jensen, Senior Developer' }))
    expect(await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'My interviews', current: false })).toHaveAttribute('href', '/my-interviews')
  })

  test('shows the latest first and filters by status, kept in the address; other statuses are ignored', async () => {
    const { requests } = backend()
    const { user } = renderApp('/my-interviews?status=DRAFT&direction=UP')

    await rowNames()
    expect([...requests()[0].query.keys()].sort()).toEqual(['page', 'size', 'sort'])
    expect(screen.queryByRole('option', { name: 'Draft' })).not.toBeInTheDocument()
    expect(screen.queryByRole('option', { name: 'Cancelled' })).not.toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Order'), 'Latest first')
    await waitFor(() => expect(screen.getAllByRole('rowheader')[0]).toHaveTextContent('Maria Jensen, Senior Developer'))
    expect(requests().at(-1)?.query.get('direction')).toBe('DESC')

    await user.selectOptions(screen.getByLabelText('Status'), 'In progress')
    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(1))
    expect(screen.getByRole('rowheader')).toHaveTextContent('Emma Clarke, Technical Screening')
    expect(requests().at(-1)?.query.get('status')).toBe('IN_PROGRESS')
  })

  test('opens the page in the address and moves between pages', async () => {
    const { requests } = backend(['INTERVIEWER'], (request) => {
      if (request.path !== LIST) {
        return undefined
      }
      const number = Number(request.query.get('page') ?? '0')
      const { templateVersion: _v, competencies: _c, questions: _q, ...row } = workspace({ id: 9100 + number, templateName: `Template ${number + 1}` })
      return jsonResponse(200, { content: [row], page: number, size: 20, totalElements: 21, totalPages: 2 })
    })
    const { user } = renderApp('/my-interviews?page=1')

    expect(await screen.findByRole('rowheader', { name: 'Maria Jensen, Template 2' })).toBeInTheDocument()
    expect(requests()[0].query.get('page')).toBe('1')
    await user.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByRole('rowheader', { name: 'Maria Jensen, Template 1' })).toBeInTheDocument()
    expect(requests().at(-1)?.query.get('page')).toBe('0')
  })

  test('says when a status has no interviews', async () => {
    const { stored } = backend()
    stored.delete(STARTED)
    renderApp('/my-interviews?status=IN_PROGRESS')

    expect(await screen.findByText('None of your interviews has this status.')).toBeInTheDocument()
  })

  test('says when there are no interviews yet', async () => {
    backend(['INTERVIEWER'], (request) => (request.path === LIST ? jsonResponse(200, page([])) : undefined))
    renderApp('/my-interviews')

    expect(await screen.findByText(/You have no interviews yet\./)).toBeInTheDocument()
  })

  test('says when the list cannot be loaded', async () => {
    backend(['INTERVIEWER'], (request) => (request.path === LIST ? problemResponse(500, 'Internal details') : undefined))
    renderApp('/my-interviews')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
  })
})

describe('interview workspace', () => {
  test('shows the interview and a reminder that the answers are confidential, without any action', async () => {
    backend()
    renderApp(`/my-interviews/${UPCOMING}`)

    expect(await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByText('Scheduled')).toBeInTheDocument()
    expect(screen.getByText('Template').nextElementSibling).toHaveTextContent('Senior Developer (as of version 1)')
    expect(document.querySelector('time[datetime="2099-05-06T13:00:00Z"]')).not.toBeNull()
    expect(screen.getByText('90 minutes')).toBeInTheDocument()
    expect(screen.getByText('Interviewers').nextElementSibling).toHaveTextContent('Jonas BergAda Lovelace')
    expect(screen.getByText(/Expected answers and rubrics are confidential/)).toBeInTheDocument()
    expect(within(screen.getByRole('main')).queryByRole('button')).toBeNull()
    expect(screen.queryByText(/@example\.com/)).not.toBeInTheDocument()
  })

  test('groups the questions by competency, numbered in interview order, with a contents list', async () => {
    backend()
    renderApp(`/my-interviews/${UPCOMING}`)

    await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })
    expect(screen.getAllByRole('heading', { level: 2 }).map((heading) => heading.textContent)).toEqual([
      'Contents',
      'Java and JVM',
      'System Design',
      'Leadership',
      // Below the questions; before the interview starts, only a note (EVA-06)
      'Your evaluation',
    ])
    expect(screen.getAllByRole('heading', { level: 3 }).map((heading) => heading.textContent)).toEqual([
      '2. Garbage collection',
      '3. Streams',
      '1. Design a URL shortener',
    ])
    expect(screen.getByText('Backend · weight 50% · mandatory, minimum score 3')).toBeInTheDocument()
    expect(screen.getByText('Architecture · weight 30% · not mandatory')).toBeInTheDocument()
    expect(screen.getByText('Leadership · weight 20% · mandatory')).toBeInTheDocument()
    expect(screen.getByText('No questions for this competency.')).toBeInTheDocument()

    const contents = screen.getByRole('navigation', { name: 'Contents' })
    const link = within(contents).getByRole('link', { name: '1. Design a URL shortener' })
    expect(link).toHaveAttribute('href', '#question-251')
    expect(document.getElementById('question-251')).toHaveAccessibleName('1. Design a URL shortener')
    expect(within(contents).getAllByRole('link').map((item) => item.textContent)).toEqual([
      '2. Garbage collection',
      '3. Streams',
      '1. Design a URL shortener',
    ])
    // A competency without questions is named, without an empty list
    expect(within(contents).getByText('(no questions)')).toBeInTheDocument()
    expect(within(contents).getAllByRole('list')).toHaveLength(3)
  })

  test('shows a question of a competency that is not listed under "Other questions"', async () => {
    const { stored } = backend()
    const current = workspace({ id: UPCOMING })
    stored.set(UPCOMING, { ...current, questions: [...current.questions, { ...current.questions[1], questionId: 999, competencyId: 777, title: 'Orphan' }] })
    renderApp(`/my-interviews/${UPCOMING}`)

    const others = await screen.findByRole('region', { name: 'Other questions' })
    expect(within(others).getByRole('heading', { level: 3 })).toHaveTextContent('4. Orphan')
    expect(within(screen.getByRole('navigation', { name: 'Contents' })).getByRole('link', { name: '4. Orphan' })).toHaveAttribute('href', '#question-999')
  })

  test('shows the full content of each question', async () => {
    backend()
    renderApp(`/my-interviews/${UPCOMING}`)

    const question = await screen.findByRole('region', { name: '1. Design a URL shortener' })
    expect(within(question).getByText('System design · Expert · 25 minutes (estimated 30) · version 1')).toBeInTheDocument()
    expect(within(question).getByText(/It handles 10,000 writes a second\./)).toBeInTheDocument()
    expect(within(question).getByText('Hashing or a counter, a key-value store, caching of hot keys.')).toBeInTheDocument()
    const rubric = within(question).getByRole('table', { name: /^Rubric of Design a URL shortener/ })
    expect(within(rubric).getAllByRole('row').slice(1).map((row) => row.textContent)).toEqual([
      '1No design.',
      '2A single server.',
      '3Storage and hashing.',
      '4Scaling and caching.',
      '5Trade-offs explained.',
    ])
    expect(within(question).getByText('Traffic doubles on Black Friday.')).toBeInTheDocument()
    expect(within(question).getAllByRole('listitem').map((item) => item.textContent)).toEqual(['How do you expire links?', 'How do you count clicks?'])

    const gc = screen.getByRole('region', { name: '2. Garbage collection' })
    expect(within(gc).getByText('Theoretical · Advanced · 10 minutes · version 2')).toBeInTheDocument()
    expect(within(gc).getAllByText('None.')).toHaveLength(2)
  })

  test.each([
    ['a draft', DRAFTED],
    ['a cancelled interview', DROPPED],
    ['an interview of other interviewers', OTHERS],
    ['an unknown interview', 9999],
  ])('reveals nothing about %s', async (_case, id) => {
    backend()
    renderApp(`/my-interviews/${id}`)

    expect(await screen.findByRole('alert')).toHaveTextContent('This interview was not found or is not assigned to you.')
    expect(screen.getByRole('heading', { name: 'Interview' })).toBeInTheDocument()
    expect(screen.queryByText(/Maria Jensen/)).not.toBeInTheDocument()
  })

  test('offers to try again when the workspace cannot be loaded', async () => {
    let failing = true
    backend(['INTERVIEWER'], (request) => {
      if (request.path.endsWith('/workspace') && failing) {
        failing = false
        return problemResponse(500, 'Internal details')
      }
      return undefined
    })
    const { user } = renderApp(`/my-interviews/${DONE}`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    await user.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Completed')).toBeInTheDocument()
  })
})

describe('questions by competency', () => {
  test('keeps the competency order, the interview order within it, and questions of unlisted competencies', () => {
    const { competencies, questions } = workspace({ id: 1 })
    const orphan = { ...questions[0], questionId: 999, competencyId: 777 }
    const { groups, others } = questionsByCompetency({ competencies, questions: [orphan, ...questions] })

    expect(groups.map(({ competency, questions: items }) => [competency.name, items.map((item) => item.questionId)])).toEqual([
      ['Java and JVM', [241, 243]],
      ['System Design', [251]],
      ['Leadership', []],
    ])
    expect(others.map((item) => item.questionId)).toEqual([999])
  })
})
