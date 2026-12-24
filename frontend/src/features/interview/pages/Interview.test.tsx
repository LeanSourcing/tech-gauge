import { screen, waitFor, within } from '@testing-library/react'
import type { Location } from 'react-router'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse, staleVersionResponse } from '../../../test/fetchStub'
import { page } from '../../../test/fixtures'
import { renderApp } from '../../../test/renderApp'
import { isDay, schedulingIssues, startOfDay } from '../types'
import {
  backend,
  CANCELLED,
  COMPLETED,
  DEVELOPER,
  DRAFT,
  EMMA,
  FUTURE,
  IN_PROGRESS,
  JONAS,
  MARIA,
  PAST,
  PRIYA,
  READY,
  SCHEDULED,
  SOFIA,
} from './interviewTestBackend'

const LIST = '/api/v1/interviews'

/** The candidate links of the list's rows, in order; each names the template for screen readers. */
async function rowNames() {
  const table = await screen.findByRole('table', { name: /^Interviews, \d+ in total$/ })
  return within(table)
    .getAllByRole('rowheader')
    .map((cell) => cell.textContent)
}

describe('interview access', () => {
  test.each<ApplicationRole[]>([['HR'], ['HR', 'TECHNICAL_ADMIN']])('is offered to %j', async (...roles) => {
    backend(roles)
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Interviews' })).toHaveAttribute('href', '/interviews')
  })

  test.each<ApplicationRole>(['TECHNICAL_ADMIN', 'INTERVIEWER', 'HIRING_MANAGER'])('is neither offered nor shown to %s', async (role) => {
    const { allRequests } = backend([role])
    renderApp(`/interviews/${SCHEDULED}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Interviews' })).not.toBeInTheDocument()
    expect(screen.queryByText(/Maria Jensen/)).not.toBeInTheDocument()
    expect(allRequests.filter((request) => request.path.startsWith(LIST))).toHaveLength(0)
  })
})

describe('interview list', () => {
  test('shows the interviews soonest first, those without a time last, and opens them', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interviews')

    expect(await rowNames()).toEqual([
      'Maria Jensen, Technical Screening',
      'Emma Clarke, Technical Screening',
      'Emma Clarke, Technical Screening',
      'Maria Jensen, Senior Developer',
      'Emma Clarke, Senior Developer',
      'Emma Clarke, Senior Developer',
    ])
    const query = requests('GET').find((request) => request.path === LIST)?.query
    expect(query?.get('sort')).toBe('scheduledAt')
    expect(query?.has('direction')).toBe(false)
    const rows = screen.getAllByRole('row')
    expect(rows[1].querySelector(`time[datetime="${PAST}"]`)).not.toBeNull()
    expect(rows[1]).toHaveTextContent(/60 minutes.*Maria Jensen.*Senior Software Developer.*Technical Screening.*Jonas Berg.*Priya Nair.*Completed/)
    expect(rows[4]).toHaveTextContent(/90 minutes.*Jonas Berg.*Sofia Marin \(no longer available\).*Scheduled/)
    expect(rows[5]).toHaveTextContent(/Not planned yet.*Cancelled/)
    expect(rows[6]).toHaveTextContent(/Not planned yet.*None yet.*Draft/)

    await user.click(within(rows[4]).getByRole('link', { name: 'Maria Jensen, Senior Developer' }))
    expect(await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'All interviews' })).toHaveAttribute('href', '/interviews')
  })

  test('shows the latest first, still without a time last', async () => {
    const { requests } = backend()
    const { user } = renderApp('/interviews')

    await rowNames()
    await user.selectOptions(screen.getByLabelText('Order'), 'Latest first')

    await waitFor(() => expect(requests('GET').at(-1)?.query.get('direction')).toBe('DESC'))
    await waitFor(() => expect(screen.getAllByRole('rowheader')[0]).toHaveTextContent('Maria Jensen, Senior Developer'))
    expect(await rowNames()).toEqual([
      'Maria Jensen, Senior Developer',
      'Emma Clarke, Technical Screening',
      'Maria Jensen, Technical Screening',
      'Emma Clarke, Technical Screening',
      'Emma Clarke, Senior Developer',
      'Emma Clarke, Senior Developer',
    ])
  })

  test('filters by status and interviewer, keeps them in the address and ignores invalid values', async () => {
    const locations: Location[] = []
    const { requests } = backend()
    const { user } = renderApp('/interviews?status=OPEN&interviewerUserId=x&from=2026-02-30&direction=UP', {
      onLocation: (location) => locations.push(location),
    })

    await rowNames()
    const first = requests('GET').find((request) => request.path === LIST)?.query
    expect([...(first?.keys() ?? [])].sort()).toEqual(['page', 'size', 'sort'])
    expect(screen.getByRole('option', { name: 'Jonas Berg' })).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Interviewer'), 'Jonas Berg')
    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(2))
    expect(requests('GET').at(-1)?.query.get('interviewerUserId')).toBe(String(JONAS.id))
    await user.selectOptions(screen.getByLabelText('Status'), 'Scheduled')
    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(1))
    expect(requests('GET').at(-1)?.query.get('status')).toBe('SCHEDULED')
    expect(locations.at(-1)?.search).toContain(`interviewerUserId=${JONAS.id}`)
    expect(locations.at(-1)?.search).toContain('status=SCHEDULED')

    await user.selectOptions(screen.getByLabelText('Status'), 'Draft')
    expect(await screen.findByText('No interviews match the filters.')).toBeInTheDocument()
  })

  test('keeps an interviewer from the address who is no longer an option', async () => {
    const { requests } = backend()
    renderApp(`/interviews?interviewerUserId=${SOFIA.id}`)

    expect(await rowNames()).toEqual(['Maria Jensen, Senior Developer'])
    expect(requests('GET').find((request) => request.path === LIST)?.query.get('interviewerUserId')).toBe(String(SOFIA.id))
    await waitFor(() => expect(screen.getByLabelText('Interviewer')).toHaveDisplayValue('Other interviewer'))
  })

  test('sends the days as instants in the browser time zone, the end day included', async () => {
    const { requests } = backend()
    renderApp('/interviews?from=2099-03-04&to=2099-03-04')

    expect(await rowNames()).toEqual(['Emma Clarke, Technical Screening'])
    const query = requests('GET').find((request) => request.path === LIST)?.query
    expect(query?.get('from')).toBe(startOfDay('2099-03-04'))
    expect(query?.get('to')).toBe(startOfDay('2099-03-05'))
    // Independent of the helper: local midnight of the 4th and of the 5th, a day apart (23 or 25 hours across DST)
    const [start, end] = [new Date(query?.get('from') ?? ''), new Date(query?.get('to') ?? '')]
    expect([start.getFullYear(), start.getMonth(), start.getDate(), start.getHours(), start.getMinutes()]).toEqual([2099, 2, 4, 0, 0])
    expect([end.getFullYear(), end.getMonth(), end.getDate(), end.getHours(), end.getMinutes()]).toEqual([2099, 2, 5, 0, 0])
    expect([23, 24, 25]).toContain((end.getTime() - start.getTime()) / 3_600_000)
    expect(screen.getByLabelText('From')).toHaveValue('2099-03-04')
    expect(screen.getByLabelText('To')).toHaveValue('2099-03-04')
  })

  test('says when the end date is before the start date, without asking the backend', async () => {
    const { requests } = backend()
    renderApp('/interviews?from=2099-03-05&to=2099-03-04')

    expect(await screen.findByRole('alert')).toHaveTextContent('The end date is before the start date.')
    expect(requests('GET').filter((request) => request.path === LIST)).toHaveLength(0)
  })

  test("shows one candidate's interviews, named from the results, and clears the filter", async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interviews?candidateId=${MARIA.id}`)

    expect(await rowNames()).toEqual(['Maria Jensen, Technical Screening', 'Maria Jensen, Senior Developer'])
    expect(screen.getByText(/Showing the interviews of Maria Jensen\./)).toBeInTheDocument()
    expect(requests('GET').find((request) => request.path === LIST)?.query.get('candidateId')).toBe(String(MARIA.id))

    await user.click(screen.getByRole('button', { name: 'Show every candidate' }))
    await waitFor(() => expect(screen.getAllByRole('rowheader')).toHaveLength(6))
    expect(screen.queryByText(/Showing the interviews of/)).not.toBeInTheDocument()
  })

  test('says when a candidate has no interviews', async () => {
    backend()
    renderApp('/interviews?candidateId=999')

    expect(await screen.findByText('No interviews match the filters.')).toBeInTheDocument()
    expect(screen.getByText(/Showing the interviews of one candidate\./)).toBeInTheDocument()
  })

  test('opens the page in the address and moves between pages', async () => {
    const { requests } = backend(['HR'], (request) => {
      if (request.path !== LIST) {
        return undefined
      }
      const number = Number(request.query.get('page') ?? '0')
      const row = { id: 900 + number, candidate: EMMA, candidateApplicationId: 811, engineeringRole: DEVELOPER, templateId: 601,
        templateName: `Template ${number + 1}`, scheduledAt: null, durationMinutes: 60, status: 'DRAFT' as const, interviewers: [],
        version: 0, createdAt: PAST, updatedAt: PAST }
      return jsonResponse(200, { content: [row], page: number, size: 20, totalElements: 21, totalPages: 2 })
    })
    const { user } = renderApp('/interviews?page=1')

    expect(await screen.findByRole('rowheader', { name: 'Emma Clarke, Template 2' })).toBeInTheDocument()
    expect(requests('GET').find((request) => request.path === LIST)?.query.get('page')).toBe('1')
    await user.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByRole('rowheader', { name: 'Emma Clarke, Template 1' })).toBeInTheDocument()
    expect(requests('GET').filter((request) => request.path === LIST).at(-1)?.query.get('page')).toBe('0')
  })

  test('says when there are no interviews yet', async () => {
    backend(['HR'], (request) => (request.path === LIST ? jsonResponse(200, page([])) : undefined))
    renderApp('/interviews')

    expect(await screen.findByText('There are no interviews yet.')).toBeInTheDocument()
  })

  test('says when the list cannot be loaded', async () => {
    backend(['HR'], (request) => (request.path === LIST ? problemResponse(500, 'Internal details') : undefined))
    renderApp('/interviews')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
  })
})

describe('interview details', () => {
  test('shows the interview with its copied competencies and questions, without their content', async () => {
    backend()
    renderApp(`/interviews/${SCHEDULED}`)

    expect(await screen.findByRole('heading', { name: 'Interview with Maria Jensen' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Maria Jensen' })).toHaveAttribute('href', `/candidates/${MARIA.id}`)
    expect(screen.getByText('Senior Software Developer')).toBeInTheDocument()
    expect(screen.getByText('Template').nextElementSibling).toHaveTextContent('Senior Developer (as of version 1, when the interview was created)')
    expect(screen.getByText('90 minutes')).toBeInTheDocument()
    expect(document.querySelector('time[datetime="2099-05-06T13:00:00Z"]')).not.toBeNull()
    const interviewers = within(screen.getByText('Interviewers').nextElementSibling as HTMLElement)
      .getAllByRole('listitem')
      .map((item) => item.textContent)
    expect(interviewers).toEqual(['Jonas Berg jonas.berg@example.com', 'Sofia Marin sofia.marin@example.com No longer available'])

    const competencies = within(screen.getByRole('table', { name: 'Competencies of the interview, in display order' })).getAllByRole('row')
    expect(competencies[1]).toHaveTextContent('Java and JVMBackend60%Yes3')
    expect(competencies[2]).toHaveTextContent('System DesignArchitecture40%No–')
    const questions = within(screen.getByRole('table', { name: 'Questions of the interview, in interview order' })).getAllByRole('row')
    expect(questions[1]).toHaveTextContent('Garbage collectionJava and JVMTheoreticalAdvanced15 (estimated 10)')
    expect(questions[2]).toHaveTextContent('Design a URL shortenerSystem DesignSystem designExpert– (estimated 30)')
    expect(screen.getByText(/Only the interviewers see the questions' content/)).toBeInTheDocument()

    expect(screen.getByRole('button', { name: 'Start' })).toBeEnabled()
    expect(screen.getByRole('button', { name: 'Cancel interview' })).toBeEnabled()
    expect(screen.queryByRole('button', { name: 'Schedule' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Complete' })).not.toBeInTheDocument()
  })

  test('explains what a draft needs before it can be scheduled', async () => {
    backend()
    renderApp(`/interviews/${DRAFT}`)

    const schedule = await screen.findByRole('button', { name: 'Schedule' })
    expect(schedule).toBeDisabled()
    expect(schedule).toHaveAccessibleDescription(/Before it can be scheduled, the interview needs \(set them with Edit time and Change interviewers\): A time\. At least one interviewer\./)
    expect(screen.getByRole('button', { name: 'Cancel interview' })).toBeEnabled()
    expect(screen.getAllByText('Not planned yet')).toHaveLength(1)
    // No interviewers and no hiring managers yet
    expect(screen.getAllByText('None yet')).toHaveLength(2)
  })

  test.each([
    ['a time that has passed', { scheduledAt: PAST, interviewers: [PRIYA] }, 'A time in the future: the planned time has passed.'],
    ['an interviewer who is no longer available', { scheduledAt: FUTURE, interviewers: [PRIYA, SOFIA] }, 'Interviewers who are all available'],
  ])('does not offer to schedule a draft with %s', async (_case, fields, reason) => {
    const { stored, requests } = backend()
    const draft = stored.get(DRAFT)
    if (draft) {
      stored.set(DRAFT, { ...draft, ...fields })
    }
    renderApp(`/interviews/${DRAFT}`)

    const schedule = await screen.findByRole('button', { name: 'Schedule' })
    expect(schedule).toBeDisabled()
    expect(schedule).toHaveAccessibleDescription(new RegExp(`^Before it can be scheduled, the interview needs \\(set them with Edit time and Change interviewers\\): ${reason.replace(/[.()]/g, '\\$&')}`))
    expect(requests('PATCH')).toHaveLength(0)
  })

  test('schedules a draft that is ready, with its version', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interviews/${READY}`)

    await user.click(await screen.findByRole('button', { name: 'Schedule' }))

    expect(await screen.findByText('The interview is now scheduled.')).toBeInTheDocument()
    expect(requests('PATCH')[0].path).toBe(`${LIST}/${READY}/status`)
    expect(requests('PATCH')[0].body).toEqual({ status: 'SCHEDULED', version: 0 })
    expect(screen.getByText('Scheduled')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start' })).toBeEnabled()
  })

  test('starts a scheduled interview without asking', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interviews/${SCHEDULED}`)

    await user.click(await screen.findByRole('button', { name: 'Start' }))

    expect(await screen.findByText('The interview has started.')).toBeInTheDocument()
    expect(requests('PATCH')[0].body).toEqual({ status: 'IN_PROGRESS', version: 1 })
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Complete' })).toBeEnabled()
  })

  test('completes an interview after confirmation, and then offers no changes', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interviews/${IN_PROGRESS}`)

    await user.click(await screen.findByRole('button', { name: 'Complete' }))
    const dialog = screen.getByRole('dialog', { name: 'Complete this interview?' })
    expect(dialog).toHaveAccessibleDescription('A completed interview cannot be changed, restarted or cancelled.')
    expect(requests('PATCH')).toHaveLength(0)
    await user.click(within(dialog).getByRole('button', { name: 'Complete the interview' }))

    expect(await screen.findByText('The interview is now completed.')).toBeInTheDocument()
    expect(requests('PATCH')[0].body).toEqual({ status: 'COMPLETED', version: 2 })
    expect(screen.getByText('The time, the interviewers and the status of a completed interview cannot be changed.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancel interview' })).not.toBeInTheDocument()
  })

  test('cancels only after confirmation', async () => {
    const { requests } = backend()
    const { user } = renderApp(`/interviews/${SCHEDULED}`)

    await user.click(await screen.findByRole('button', { name: 'Cancel interview' }))
    let dialog = screen.getByRole('dialog', { name: 'Cancel this interview?' })
    await user.click(within(dialog).getByRole('button', { name: 'Go back' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(requests('PATCH')).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Cancel interview' }))
    dialog = screen.getByRole('dialog', { name: 'Cancel this interview?' })
    await user.click(within(dialog).getByRole('button', { name: 'Cancel the interview' }))

    expect(await screen.findByText('The interview has been cancelled.')).toBeInTheDocument()
    expect(requests('PATCH')[0].body).toEqual({ status: 'CANCELLED', version: 1 })
    expect(screen.getByText('Cancelled interviews cannot be changed.')).toBeInTheDocument()
  })

  test.each([COMPLETED, CANCELLED])('offers no status change for final interview %i', async (id) => {
    backend()
    renderApp(`/interviews/${id}`)

    expect(await screen.findByText(/cannot be changed\./)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Schedule|Start|Complete|Cancel interview/ })).not.toBeInTheDocument()
  })

  test("shows the backend's reason when it refuses a change", async () => {
    const reason = 'The application is on hold or closed. Interviews are only for applications that are new or in process.'
    backend(['HR'], (request) => (request.method === 'PATCH' ? problemResponse(409, reason) : undefined))
    const { user } = renderApp(`/interviews/${SCHEDULED}`)

    await user.click(await screen.findByRole('button', { name: 'Start' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(reason)
    expect(screen.getByText('Scheduled')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Start' })).toBeEnabled()
  })

  test('offers the latest version when someone else changed the interview', async () => {
    let stale = true
    const { stored, requests } = backend(['HR'], (request) => {
      if (request.method === 'PATCH' && stale) {
        stale = false
        return staleVersionResponse()
      }
      return undefined
    })
    const { user } = renderApp(`/interviews/${READY}`)

    await user.click(await screen.findByRole('button', { name: 'Schedule' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    const current = stored.get(READY)
    if (current) {
      stored.set(READY, { ...current, interviewers: [PRIYA, JONAS], version: 4 })
    }
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    expect(await screen.findByText(/Jonas Berg/)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Schedule' }))
    expect(await screen.findByText('The interview is now scheduled.')).toBeInTheDocument()
    expect(requests('PATCH').at(-1)?.body).toEqual({ status: 'SCHEDULED', version: 4 })
  })

  test('says when the interview does not exist', async () => {
    backend()
    renderApp('/interviews/999')

    expect(await screen.findByRole('alert')).toHaveTextContent('Interview 999 was not found.')
    expect(screen.getByRole('heading', { name: 'Interview' })).toBeInTheDocument()
  })
})

describe('scheduling issues', () => {
  const now = Date.parse('2026-12-22T12:00:00Z')

  test('lists what is missing', () => {
    expect(schedulingIssues({ scheduledAt: null, interviewers: [] }, now)).toEqual(['A time.', 'At least one interviewer.'])
    expect(schedulingIssues({ scheduledAt: '2026-12-22T12:00:00Z', interviewers: [SOFIA] }, now)).toEqual([
      'A time in the future: the planned time has passed.',
      'Interviewers who are all available: replace those who are no longer available.',
    ])
    expect(schedulingIssues({ scheduledAt: FUTURE, interviewers: [JONAS] }, now)).toEqual([])
    expect(schedulingIssues({ scheduledAt: '2026-12-22T12:00:00.001Z', interviewers: [JONAS] }, now)).toEqual([])
  })

  test('reads only days that Date keeps as they are', () => {
    expect(['2026-12-22', '2028-02-29', '1900-01-01', '9998-12-31'].every(isDay)).toBe(true)
    expect(['2026-02-29', '2026-13-01', '0099-01-01', '1899-12-31', '9999-12-31', '2026-1-01', ''].some(isDay)).toBe(false)
  })
})
