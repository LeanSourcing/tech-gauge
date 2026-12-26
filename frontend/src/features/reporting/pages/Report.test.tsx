import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, describe, expect, test, vi } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { jsonResponse, problemResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { formatDayOf } from '../../../shared/format/date'
import { COMPLETED, OTHERS, PROVISIONAL, report, reportBackend, RUNNING, summaries, UNSUBMITTED } from './reportTestBackend'

const LIST = '/api/v1/reports'

function rowTexts(table: HTMLElement): string[][] {
  return within(table)
    .getAllByRole('row')
    .map((row) => [...row.children].map((cell) => cell.textContent ?? ''))
}

async function loaded() {
  return screen.findByRole('heading', { level: 1, name: /^Interview report: / })
}

describe('report access', () => {
  test('offers "Reports" to hiring managers', async () => {
    reportBackend(['HIRING_MANAGER'])
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Reports' })).toHaveAttribute('href', '/reports')
  })

  test.each<ApplicationRole>(['HR', 'INTERVIEWER', 'TECHNICAL_ADMIN'])('does not offer "Reports" to %s', async (role) => {
    reportBackend([role])
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).queryByRole('link', { name: 'Reports' })).not.toBeInTheDocument()
  })

  test.each<ApplicationRole>(['INTERVIEWER', 'TECHNICAL_ADMIN'])('shows no report to %s, without asking the backend', async (role) => {
    const requests = reportBackend([role]).requests
    renderApp(`/reports/${COMPLETED}`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(requests.filter((request) => request.path.endsWith('/report'))).toHaveLength(0)
  })

  test('gives HR no list of reports: HR opens a report from the interview', async () => {
    const { requests } = reportBackend(['HR'])
    renderApp('/reports')

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(requests.filter((request) => request.path === LIST)).toHaveLength(0)
  })
})

describe('the report', () => {
  test("shows HR the interview, the backend's results and every submitted evaluation, without notes", async () => {
    reportBackend(['HR'])
    const { user } = renderApp(`/reports/${COMPLETED}`)

    expect(await loaded()).toHaveTextContent('Interview report: Maria Jensen')
    expect(screen.getByRole('link', { name: 'Back to the interview' })).toHaveAttribute('href', `/interviews/${COMPLETED}`)
    expect(screen.getByRole('link', { name: 'Maria Jensen' })).toHaveAttribute('href', '/candidates/701')
    expect(screen.getByText('Engineering role').nextElementSibling).toHaveTextContent('Senior Software Developer (Senior)')
    expect(screen.getByText('Template').nextElementSibling).toHaveTextContent('Technical Screening (as of version 3)')
    expect(screen.getByText('Duration').nextElementSibling).toHaveTextContent('90 minutes')
    expect(screen.getByText('Interviewer feedback is confidential: do not share it with the candidate.')).toBeInTheDocument()
    expect(screen.queryByText(/Provisional/)).not.toBeInTheDocument()

    // The same views and numbers as HR's results
    const progress = screen.getByRole('list', { name: 'Progress of the interviewers' })
    expect(within(progress).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      expect.stringMatching(/^Jonas Berg: Submitted/),
      expect.stringMatching(/^Sofia Marin: Submitted/),
    ])
    expect(screen.getByRole('heading', { level: 2, name: 'Results' })).toBeInTheDocument()
    expect(screen.getByText('Overall score').nextElementSibling).toHaveTextContent('3.48 of 5')
    expect(screen.getByText('Mandatory thresholds').nextElementSibling).toHaveTextContent('Not met Spring Framework')
    expect(screen.getByText('Recommendations').nextElementSibling).toHaveTextContent('Jonas Berg: NoSofia Marin: Yes')
    expect(screen.queryByText('They inform the hiring decision; people make it.', { exact: false })).not.toBeInTheDocument()
    expect(screen.getByText('Scores by competency')).toHaveClass('visually-hidden')
    expect(rowTexts(screen.getByRole('table', { name: 'Scores by competency' }))).toEqual([
      ['Competency', 'Weight', 'Minimum score', 'Jonas Berg', 'Sofia Marin', 'Combined', 'Threshold', 'Notes'],
      ['Java and JVM', '40%', '3 (mandatory)', '3.00', '5.00', '4.00', 'Met', 'Interviewers disagree'],
      ['Spring Framework', '35%', '3 (mandatory)', '2.00', '3.00', '2.50', 'Not met', 'Below minimum: Jonas Berg'],
      ['Database Design', '25%', 'Not mandatory', '4.00', '4.00', '4.00', '–', '–'],
    ])

    // One tab per evaluation, the first one selected and shown alone
    const tabs = within(screen.getByRole('navigation', { name: 'Submitted evaluations of the interviewers' })).getAllByRole('link')
    expect(tabs.map((tab) => tab.textContent)).toEqual([
      '1 Jonas Berg: Recommendation: No \u00b7 2.90 of 5',
      '2 Sofia Marin: Recommendation: Yes \u00b7 4.05 of 5',
    ])
    expect(tabs.map((tab) => tab.getAttribute('aria-current'))).toEqual(['true', null])
    expect(screen.queryByRole('article', { name: 'Sofia Marin' })).not.toBeInTheDocument()
    const berg = screen.getByRole('article', { name: 'Jonas Berg' })
    expect(berg).toHaveTextContent('Recommendation: No · Own overall score: 2.90 of 5')
    expect(rowTexts(within(berg).getAllByRole('table')[0])[2]).toEqual(['Spring Framework', '2.00', 'Could not explain transaction propagation.'])
    expect(within(berg).getByText('Weaknesses').nextElementSibling).toHaveTextContent('Transactions and Spring Boot configuration.')
    // The marked questions by number and title; no note column
    expect(rowTexts(within(berg).getByRole('table', { name: 'Question scores of Jonas Berg' }))).toEqual([
      ['Question', 'Score'],
      ['1. Garbage collection', '3 – Meets expected level'],
      ['2. Transaction propagation', 'Not asked'],
    ])
    expect(within(berg).getByText('Question scores of Jonas Berg')).toHaveClass('visually-hidden')
    // The question scores come before the written texts
    const scores = within(berg).getByRole('table', { name: 'Question scores of Jonas Berg' })
    expect(scores.compareDocumentPosition(within(berg).getByText('General feedback')) & Node.DOCUMENT_POSITION_FOLLOWING).toBeTruthy()
    await user.click(tabs[1])
    expect(screen.queryByRole('article', { name: 'Jonas Berg' })).not.toBeInTheDocument()
    expect(tabs.map((tab) => tab.getAttribute('aria-current'))).toEqual([null, 'true'])
    const marin = screen.getByRole('article', { name: 'Sofia Marin' })
    expect(marin).toHaveTextContent('Recommendation: Yes · Own overall score: 4.05 of 5')
    expect(within(marin).getByText('No question scores.')).toBeInTheDocument()
  })

  test('selects the evaluation from the address', async () => {
    reportBackend(['HR'])
    renderApp(`/reports/${COMPLETED}?evaluation=10`)

    await loaded()
    expect(screen.getByRole('article', { name: 'Sofia Marin' })).toBeInTheDocument()
    expect(screen.queryByRole('article', { name: 'Jonas Berg' })).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /^2 Sofia Marin/ })).toHaveAttribute('aria-current', 'true')
  })

  test('takes a hiring manager back to their reports, without a link to the candidate', async () => {
    reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${COMPLETED}`)

    await loaded()
    expect(screen.getByRole('link', { name: 'All reports' })).toHaveAttribute('href', '/reports')
    expect(screen.queryByRole('link', { name: 'Maria Jensen' })).not.toBeInTheDocument()
    expect(screen.getByText('Candidate').nextElementSibling).toHaveTextContent('Maria Jensen')
  })

  test('marks the results as provisional while an interviewer has not submitted, and never shows a draft', async () => {
    reportBackend()
    renderApp(`/reports/${PROVISIONAL}`)

    await loaded()
    expect(screen.getByText(/^Provisional: 1 of 2 interviewers have submitted\./)).toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'Progress of the interviewers' })).getAllByRole('listitem')[1]).toHaveTextContent('Sofia Marin: In progress')
    expect(screen.getAllByRole('article')).toHaveLength(1)
  })

  test('says when no evaluation was submitted, without results', async () => {
    reportBackend()
    renderApp(`/reports/${UNSUBMITTED}`)

    await loaded()
    expect(screen.getByText('No evaluation was submitted for this interview.')).toBeInTheDocument()
    expect(within(screen.getByRole('list', { name: 'Progress of the interviewers' })).getByRole('listitem')).toHaveTextContent('Jonas Berg: Not started')
    expect(screen.queryByRole('heading', { name: 'Results' })).not.toBeInTheDocument()
  })

  test.each([OTHERS, 999])("gives the same words for a report the hiring manager may not see (%i)", async (id) => {
    reportBackend()
    renderApp(`/reports/${id}`)

    expect(await screen.findByRole('alert')).toHaveTextContent("This report was not found, or you are not one of the interview's hiring managers.")
    expect(screen.queryByText(String(id))).not.toBeInTheDocument()
  })

  test('tells HR that a report was not found, or is not there yet, in its own words', async () => {
    reportBackend(['HR'])
    const { unmount } = renderApp('/reports/999')

    expect(await screen.findByRole('alert')).toHaveTextContent(/^This report was not found\.$/)
    unmount()

    renderApp(`/reports/${RUNNING}`)
    expect(await screen.findByRole('alert')).toHaveTextContent('The report is available once the interview is completed.')
  })

  test("shows a user with both roles HR's page, for any interview", async () => {
    reportBackend(['HR', 'HIRING_MANAGER'])
    renderApp(`/reports/${OTHERS}`)

    await loaded()
    expect(screen.getByRole('link', { name: 'Back to the interview' })).toHaveAttribute('href', `/interviews/${OTHERS}`)
    expect(screen.getByRole('link', { name: 'Maria Jensen' })).toHaveAttribute('href', '/candidates/701')
  })

  test('says when the report cannot be loaded, and loads it again', async () => {
    let failing = true
    reportBackend(['HIRING_MANAGER'], summaries(), (request) =>
      failing && request.path.endsWith('/report') ? problemResponse(500, 'Internal details') : undefined,
    )
    const { user } = renderApp(`/reports/${COMPLETED}`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByText('Internal details')).not.toBeInTheDocument()
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await loaded()).toHaveTextContent('Interview report: Maria Jensen')
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('says when the interview is not completed yet', async () => {
    reportBackend()
    renderApp(`/reports/${RUNNING}`)

    expect(await screen.findByRole('alert')).toHaveTextContent('The report is available once the interview is completed.')
  })
})

describe('printing or saving the report as PDF', () => {
  afterEach(() => {
    vi.restoreAllMocks()
    document.title = 'TechGauge'
  })

  test("opens the browser's print dialog", async () => {
    const print = vi.spyOn(window, 'print').mockImplementation(() => undefined)
    reportBackend()
    const { user } = renderApp(`/reports/${COMPLETED}`)

    await loaded()
    await user.click(screen.getByRole('button', { name: 'Print or save as PDF' }))

    expect(print).toHaveBeenCalledTimes(1)
  })

  test('leaves the button and the back link off the paper', async () => {
    reportBackend()
    renderApp(`/reports/${COMPLETED}`)

    await loaded()
    expect(screen.getByRole('button', { name: 'Print or save as PDF' }).closest('.no-print')).not.toBeNull()
    expect(screen.getByRole('link', { name: 'All reports' }).closest('.no-print')).not.toBeNull()
    expect(screen.getByRole('heading', { level: 1 }).closest('.no-print')).toBeNull()
    expect(screen.getByText('Interviewer feedback is confidential: do not share it with the candidate.').closest('.no-print')).toBeNull()
  })

  test('says on paper only who printed it and when, taking the time again when printed', async () => {
    reportBackend()
    renderApp(`/reports/${COMPLETED}`)

    await loaded()
    const printed = screen.getByText(/^Printed/)
    expect(printed).toHaveClass('print-only')
    expect(printed).toHaveTextContent(/^Printed .+ by Ada Lovelace$/)
    const before = printed.querySelector('time')?.getAttribute('datetime')
    await new Promise((resolve) => setTimeout(resolve, 5))
    window.dispatchEvent(new Event('beforeprint'))

    // At once: the browser lays out the page for print right after the event
    expect(printed.querySelector('time')?.getAttribute('datetime')).not.toBe(before)
  })

  test("names the tab, and so the PDF, after the candidate and the day, and puts the app's name back on leaving", async () => {
    document.title = 'TechGauge'
    reportBackend()
    const { unmount } = renderApp(`/reports/${COMPLETED}`)

    await loaded()
    await waitFor(() => expect(document.title).toBe(`Interview report – Maria Jensen – ${formatDayOf('2026-12-18T09:00:00Z')}`))
    unmount()
    expect(document.title).toBe('TechGauge')
  })

  test('names the tab without a day when the interview had no time', async () => {
    document.title = 'TechGauge'
    reportBackend(['HIRING_MANAGER'], summaries(), (request) =>
      request.path.endsWith(`/${COMPLETED}/report`) ? jsonResponse(200, { ...report(), scheduledAt: null }) : undefined,
    )
    renderApp(`/reports/${COMPLETED}`)

    await loaded()
    await waitFor(() => expect(document.title).toBe('Interview report – Maria Jensen'))
  })

  test('names the tab after the report shown when moving to another one', async () => {
    document.title = 'TechGauge'
    reportBackend()
    const { user } = renderApp(`/reports/${COMPLETED}`)

    await loaded()
    await waitFor(() => expect(document.title).toMatch(/^Interview report – Maria Jensen/))
    await user.click(screen.getByRole('link', { name: 'All reports' }))
    await screen.findByRole('heading', { level: 1, name: 'Reports' })
    expect(document.title).toBe('TechGauge')
    await user.click(screen.getByRole('link', { name: 'Candidate 2, Technical Screening' }))

    // Report 601 is not the hiring manager's: no report, and the app's name again
    await screen.findByRole('alert')
    expect(document.title).toBe('TechGauge')
  })

  test('puts the evaluations under their heading, in the section that starts a new page', async () => {
    reportBackend()
    renderApp(`/reports/${COMPLETED}`)

    await loaded()
    const section = screen.getByRole('region', { name: 'Submitted evaluations' })
    // On paper every evaluation is listed, the ones not selected too, each a sibling of the one before it
    const articles = within(section).getAllByRole('article', { hidden: true })
    expect(articles).toHaveLength(2)
    expect(articles[1].previousElementSibling).toBe(articles[0])
    // The classes of `reporting.module.css` whose print rules start the pages
    expect(section.className).toMatch(/evaluations/)
    expect(articles.every((article) => /(^|[ _])evaluation([ _]|$)/.test(article.className))).toBe(true)
    expect(screen.getByRole('navigation', { name: 'Submitted evaluations of the interviewers' })).toHaveClass('no-print')
  })

  test.each([OTHERS, RUNNING])('offers no printing and keeps the title without a report (%i)', async (id) => {
    document.title = 'TechGauge'
    reportBackend()
    renderApp(`/reports/${id}`)

    await screen.findByRole('alert')
    expect(screen.queryByRole('button', { name: 'Print or save as PDF' })).not.toBeInTheDocument()
    expect(screen.queryByText(/^Printed/)).not.toBeInTheDocument()
    expect(document.title).toBe('TechGauge')
  })
})

describe("the hiring manager's reports", () => {
  test('lists the reports newest first, and opens them', async () => {
    const { requests } = reportBackend()
    renderApp('/reports')

    const table = await screen.findByRole('table', { name: 'Your reports, 3 in total' })
    expect(rowTexts(table).slice(1).map((row) => row.slice(1))).toEqual([
      ['Candidate 1, Technical Screening', 'Senior Software Developer (Senior)', 'Technical Screening', '1 of 2 submitted', 'Not decided'],
      ['Candidate 2, Technical Screening', 'Senior Software Developer (Senior)', 'Technical Screening', '2 of 2 submitted', 'Hire'],
      ['Candidate 3, Technical Screening', 'Senior Software Developer (Senior)', 'Technical Screening', '2 of 2 submitted', 'Do not hire'],
    ])
    expect(screen.getByRole('link', { name: 'Candidate 1, Technical Screening' })).toHaveAttribute('href', '/reports/600')
    const sent = requests.find((request) => request.path === LIST)
    expect(sent?.query.get('direction')).toBeNull()
    expect(sent?.query.get('sort')).toBe('scheduledAt')
  })

  test('shows the oldest first when asked, and keeps the order in the address', async () => {
    const { requests } = reportBackend()
    const { user } = renderApp('/reports')

    await screen.findByRole('table', { name: /Your reports/ })
    await user.selectOptions(screen.getByLabelText('Order'), 'Oldest first')

    await waitFor(() => expect(screen.getAllByRole('rowheader')[0]).toHaveTextContent('Candidate 3'))
    expect(requests.filter((request) => request.path === LIST).at(-1)?.query.get('direction')).toBe('ASC')
  })

  test('moves between pages', async () => {
    const { requests } = reportBackend(['HIRING_MANAGER'], summaries(21))
    const { user } = renderApp('/reports?page=1')

    expect(await screen.findByRole('rowheader', { name: 'Candidate 21, Technical Screening' })).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Previous' }))
    expect(await screen.findByRole('rowheader', { name: 'Candidate 1, Technical Screening' })).toBeInTheDocument()
    expect(requests.filter((request) => request.path === LIST).at(-1)?.query.get('page')).toBe('0')
  })

  test('says when the list cannot be loaded, and loads it again', async () => {
    let failing = true
    reportBackend(['HIRING_MANAGER'], summaries(), (request) => (failing && request.path === LIST ? problemResponse(500, 'Internal details') : undefined))
    const { user } = renderApp('/reports')

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    failing = false
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('table', { name: 'Your reports, 3 in total' })).toBeInTheDocument()
  })

  test('says when there are no reports yet', async () => {
    reportBackend(['HIRING_MANAGER'], [])
    renderApp('/reports')

    expect(await screen.findByText('No reports yet. They appear here once HR assigns you to an interview and it is completed.')).toBeInTheDocument()
  })
})
