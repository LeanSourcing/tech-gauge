import { screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import type { UserEvent } from '@testing-library/user-event'
import { jsonResponse, problemResponse, type RecordedRequest } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { COMPLETED, decision, DECIDED, OTHERS, PROVISIONAL, report, reportBackend, RUNNING, UNSUBMITTED } from './reportTestBackend'

const REASON = 'Strong Java.\nSpring can be learned on the job.'

function decisionSection() {
  return screen.findByRole('region', { name: 'Hiring decision' })
}

function beforeUnload(): boolean {
  const event = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(event)
  return event.defaultPrevented
}

/** Asks to record the decision and confirms it. */
async function confirm(user: UserEvent) {
  await user.click(screen.getByRole('button', { name: 'Record decision' }))
  await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Record decision' }))
}

function postsOf(requests: RecordedRequest[]) {
  return requests.filter((request) => request.method === 'POST' && request.path.endsWith('/hiring-decision'))
}

/** Opens the recording page of the completed report and fills in Hire with the reason. */
async function fillIn(roles: ApplicationRole[] = ['HIRING_MANAGER'], override?: Parameters<typeof reportBackend>[2]) {
  const backend = reportBackend(roles, undefined, override)
  const view = renderApp(`/reports/${COMPLETED}/decision`)
  await view.user.click(await screen.findByRole('radio', { name: 'Hire' }))
  await view.user.click(screen.getByLabelText('Reason'))
  await view.user.paste(REASON)
  return { ...view, requests: backend.requests }
}

describe("the report's hiring decision", () => {
  test('offers the hiring manager to record it while there is none', async () => {
    reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${COMPLETED}`)

    const section = await decisionSection()
    expect(section).toHaveTextContent('No hiring decision yet.')
    expect(section).not.toHaveTextContent("The interview's hiring managers record it.")
    const link = within(section).getByRole('link', { name: 'Record hiring decision' })
    expect(link).toHaveAttribute('href', `/reports/${COMPLETED}/decision`)
    // On paper the section, without the link
    expect(link.closest('.no-print')).not.toBeNull()
    expect(section.closest('.no-print')).toBeNull()
  })

  test('tells HR who records it, without a link', async () => {
    reportBackend(['HR'])
    renderApp(`/reports/${COMPLETED}`)

    const section = await decisionSection()
    expect(section).toHaveTextContent("No hiring decision yet. The interview's hiring managers record it.")
    expect(within(section).queryByRole('link')).not.toBeInTheDocument()
  })

  test.each<ApplicationRole>(['HIRING_MANAGER', 'HR'])('shows %s the decision with who recorded it, when and why', async (role) => {
    reportBackend([role])
    renderApp(`/reports/${DECIDED}`)

    const section = await decisionSection()
    expect(within(section).getByText('Do not hire').tagName).toBe('STRONG')
    expect(section).toHaveTextContent('Recorded by Otto Brandt on')
    expect(section.querySelector('time')).toHaveAttribute('datetime', '2026-12-21T14:05:00Z')
    // The reason keeps its line break
    const reason = within(section).getByText(/^Spring knowledge below the level needed\./)
    expect(reason.textContent).toBe('Spring knowledge below the level needed.\nThe mandatory threshold is not met.')
    expect(reason).toHaveClass(/multiline/)
    expect(section).not.toHaveTextContent('No hiring decision yet.')
    expect(within(section).queryByRole('link')).not.toBeInTheDocument()
  })
})

describe('recording the hiring decision', () => {
  test('shows the results it informs, and the full report a link away', async () => {
    reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${COMPLETED}/decision`)

    expect(await screen.findByRole('heading', { level: 1, name: 'Record hiring decision' })).toBeInTheDocument()
    expect(await screen.findByText('Maria Jensen, Senior Software Developer', { exact: false })).toHaveTextContent(
      'Maria Jensen, Senior Software Developer (Senior), Technical Screening',
    )
    expect(screen.getByRole('heading', { level: 2, name: 'Results' })).toBeInTheDocument()
    expect(screen.getByText('3.48 of 5')).toBeInTheDocument()
    expect(screen.getByText('Jonas Berg: No')).toBeInTheDocument()
    expect(screen.queryByText(/^Provisional:/)).not.toBeInTheDocument()
    expect(screen.getByText('They inform the hiring decision; people make it.', { exact: false })).toBeInTheDocument()
    expect(screen.getByText(/Scores and recommendations inform the decision; you make it\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Read the full report' })).toHaveAttribute('href', `/reports/${COMPLETED}`)
    expect(screen.getByRole('link', { name: 'Back to the report' })).toHaveAttribute('href', `/reports/${COMPLETED}`)
    const radios = within(screen.getByRole('group', { name: 'Decision' })).getAllByRole('radio')
    expect(radios.map((radio) => radio.getAttribute('value'))).toEqual(['HIRE', 'NO_HIRE'])
    expect(radios.every((radio) => !(radio as HTMLInputElement).checked)).toBe(true)
    expect(screen.getByLabelText('Reason')).toHaveAccessibleDescription(
      "At most 4000 characters. HR and the interview's hiring managers read it in the report.",
    )
  })

  test('says when the results are provisional, or when nothing was submitted', async () => {
    reportBackend(['HIRING_MANAGER'])
    const { unmount } = renderApp(`/reports/${PROVISIONAL}/decision`)
    expect(await screen.findByText(/^Provisional: 1 of 2 interviewers have submitted\./)).toBeInTheDocument()
    unmount()

    reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${UNSUBMITTED}/decision`)
    expect(await screen.findByText('No evaluation was submitted for this interview.')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'Results' })).not.toBeInTheDocument()
    expect(screen.getByRole('radio', { name: 'Hire' })).toBeInTheDocument()
  })

  test('asks for a decision and a reason before anything is sent', async () => {
    const { requests } = reportBackend(['HIRING_MANAGER'])
    const { user } = renderApp(`/reports/${COMPLETED}/decision`)

    await user.click(await screen.findByRole('button', { name: 'Record decision' }))

    expect(screen.getByRole('radio', { name: 'Hire' })).toHaveAccessibleDescription('Choose Hire or Do not hire.')
    expect(screen.getByLabelText('Reason')).toHaveAccessibleDescription(expect.stringContaining('Give the reason for your decision.'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()

    // Only spaces and line breaks are no reason; more than 4000 characters are too many
    await user.click(screen.getByRole('radio', { name: 'Do not hire' }))
    await user.click(screen.getByLabelText('Reason'))
    await user.paste('  \n  ')
    await user.click(screen.getByRole('button', { name: 'Record decision' }))
    expect(screen.getByLabelText('Reason')).toHaveAccessibleDescription(expect.stringContaining('Give the reason for your decision.'))
    expect(screen.getByRole('radio', { name: 'Hire' })).not.toHaveAccessibleDescription('Choose Hire or Do not hire.')
    await user.clear(screen.getByLabelText('Reason'))
    await user.paste('x'.repeat(4001))
    await user.click(screen.getByRole('button', { name: 'Record decision' }))
    expect(screen.getByLabelText('Reason')).toHaveAccessibleDescription(expect.stringContaining('Use at most 4000 characters (4001 now).'))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(postsOf(requests)).toHaveLength(0)
  })

  test('confirms the final decision, records it and shows it in the report', async () => {
    const { user, requests } = await fillIn()

    await user.click(screen.getByRole('button', { name: 'Record decision' }))
    let dialog = screen.getByRole('dialog', { name: 'Record this decision: Hire?' })
    expect(dialog).toHaveTextContent("The decision is final: you cannot change it afterwards. HR and the interview's hiring managers will see it.")
    // Keeping on editing sends nothing
    await user.click(within(dialog).getByRole('button', { name: 'Keep editing' }))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
    expect(postsOf(requests)).toHaveLength(0)

    await user.click(screen.getByRole('button', { name: 'Record decision' }))
    dialog = screen.getByRole('dialog', { name: 'Record this decision: Hire?' })
    await user.click(within(dialog).getByRole('button', { name: 'Record decision' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Interview report: Maria Jensen' })).toBeInTheDocument()
    expect(postsOf(requests).map((request) => [request.path, request.body])).toEqual([
      [`/api/v1/interviews/${COMPLETED}/hiring-decision`, { decision: 'HIRE', reason: REASON }],
    ])
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('The hiring decision has been recorded.'))
    expect(screen.getByRole('status').closest('.no-print')).not.toBeNull()
    const section = await decisionSection()
    expect(within(section).getByText('Hire').tagName).toBe('STRONG')
    expect(section).toHaveTextContent('Recorded by Ada Lovelace on')
    expect(within(section).queryByRole('link', { name: 'Record hiring decision' })).not.toBeInTheDocument()
  })

  test('says when another hiring manager decided first, with the way to the decision', async () => {
    let decided = false
    const { user } = await fillIn(['HIRING_MANAGER'], (request) => {
      if (request.method === 'POST') {
        decided = true
        return problemResponse(409, 'A hiring decision has already been recorded for this interview.')
      }
      return decided && request.path.endsWith(`/${COMPLETED}/report`)
        ? jsonResponse(200, { ...report(COMPLETED), hiringDecision: decision(), canRecordDecision: false })
        : undefined
    })

    await confirm(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('A hiring decision has already been recorded for this interview.')
    expect(await screen.findByRole('link', { name: 'View the decision' })).toHaveAttribute('href', `/reports/${COMPLETED}`)
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    // What was typed stays
    expect(screen.getByLabelText('Reason')).toHaveValue(REASON)
  })

  test('offers no way to a decision when the 409 has another reason', async () => {
    const { user, requests } = await fillIn(['HIRING_MANAGER'], (request) =>
      request.method === 'POST' ? problemResponse(409, 'A hiring decision can be recorded once the interview is completed.') : undefined,
    )

    await confirm(user)

    expect(await screen.findByRole('alert')).toHaveTextContent('A hiring decision can be recorded once the interview is completed.')
    // The report was read again: it holds no decision
    await waitFor(() => expect(requests.filter((request) => request.path.endsWith(`/${COMPLETED}/report`))).toHaveLength(2))
    expect(screen.queryByRole('link', { name: 'View the decision' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('Reason')).toHaveValue(REASON)
  })

  test("words the backend's 404 as the report does, and offers no form any more", async () => {
    let gone = false
    const { user } = await fillIn(['HIRING_MANAGER'], (request) => {
      if (request.method === 'POST') {
        gone = true
      }
      return gone ? problemResponse(404, `Interview ${COMPLETED} was not found.`) : undefined
    })

    await confirm(user)

    await waitFor(() => expect(screen.queryByRole('radio')).not.toBeInTheDocument())
    expect(screen.getByRole('alert')).toHaveTextContent("This report was not found, or you are not one of the interview's hiring managers.")
    expect(screen.queryByText(`Interview ${COMPLETED} was not found.`)).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'View the decision' })).not.toBeInTheDocument()
  })

  test("shows the backend's field errors on the fields, and the first one takes the focus", async () => {
    const { user } = await fillIn(['HIRING_MANAGER'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'The request is invalid.', [{ field: 'reason', message: 'must contain visible characters' }])
        : undefined,
    )

    await confirm(user)

    await waitFor(() =>
      expect(screen.getByLabelText('Reason')).toHaveAccessibleDescription(expect.stringContaining('must contain visible characters')),
    )
    expect(screen.getByLabelText('Reason')).toHaveFocus()
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
  })

  test('puts the focus on the first field the checks find wrong', async () => {
    reportBackend(['HIRING_MANAGER'])
    const { user } = renderApp(`/reports/${COMPLETED}/decision`)

    await user.click(await screen.findByRole('button', { name: 'Record decision' }))
    expect(screen.getByRole('radio', { name: 'Hire' })).toHaveFocus()

    await user.click(screen.getByRole('radio', { name: 'Do not hire' }))
    await user.click(screen.getByRole('button', { name: 'Record decision' }))
    expect(screen.getByLabelText('Reason')).toHaveFocus()
  })

  test('waits while the decision is sent, and says when sending fails', async () => {
    let release: () => void = () => undefined
    const held = new Promise<void>((resolve) => {
      release = resolve
    })
    const { user } = await fillIn(['HIRING_MANAGER'], (request) =>
      request.method === 'POST' ? held.then(() => problemResponse(500, 'Something went wrong.')) : undefined,
    )

    await confirm(user)

    const dialog = screen.getByRole('dialog', { name: 'Record this decision: Hire?' })
    await waitFor(() => expect(within(dialog).getByRole('button', { name: 'Record decision' })).toBeDisabled())
    expect(within(dialog).getByRole('button', { name: 'Keep editing' })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Saving…', hidden: true })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Cancel', hidden: true })).toBeDisabled()
    release()

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    await waitFor(() => expect(screen.queryByRole('dialog')).not.toBeInTheDocument())
    expect(screen.getByRole('button', { name: 'Record decision' })).toBeEnabled()
    expect(screen.getByLabelText('Reason')).toHaveValue(REASON)
  })

  test('warns before the page is left with typed text, and not after the decision is sent', async () => {
    const { user } = await fillIn()
    expect(beforeUnload()).toBe(true)

    await confirm(user)
    expect(await screen.findByRole('heading', { level: 1, name: 'Interview report: Maria Jensen' })).toBeInTheDocument()
    expect(beforeUnload()).toBe(false)
  })

  test('says when the address does not hold a valid ID, without a form', async () => {
    const { requests } = reportBackend(['HIRING_MANAGER'], undefined, (request) =>
      request.path === '/api/v1/interviews/NaN/report'
        ? problemResponse(400, 'The request contains invalid data.', [{ field: 'id', message: 'has an invalid value' }])
        : undefined,
    )
    renderApp('/reports/abc/decision')

    // The backend's answer, as checked live on 2026-12-25
    expect(await screen.findByRole('alert')).toHaveTextContent('The request contains invalid data.')
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
    expect(requests.some((request) => request.path === '/api/v1/interviews/NaN/report')).toBe(true)
  })

  test('asks before typed text is discarded, and leaves at once without any', async () => {
    const { user } = await fillIn()

    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Discard changes' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Interview report: Maria Jensen' })).toBeInTheDocument()

    await user.click(await screen.findByRole('link', { name: 'Record hiring decision' }))
    await user.click(await screen.findByRole('button', { name: 'Cancel' }))
    expect(await screen.findByRole('heading', { level: 1, name: 'Interview report: Maria Jensen' })).toBeInTheDocument()
  })

  test('offers no form once the decision is recorded', async () => {
    const { requests } = reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${DECIDED}/decision`)

    expect(await screen.findByText(/A hiring decision has already been recorded for this interview\./)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'View the decision' })).toHaveAttribute('href', `/reports/${DECIDED}`)
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
    expect(postsOf(requests)).toHaveLength(0)
  })

  test('offers no form to HR with the hiring manager role on an interview not theirs', async () => {
    reportBackend(['HR', 'HIRING_MANAGER'])
    renderApp(`/reports/${OTHERS}/decision`)

    expect(await screen.findByRole('alert')).toHaveTextContent("Only the interview's hiring managers can record its hiring decision.")
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
  })

  test.each([
    [OTHERS, "This report was not found, or you are not one of the interview's hiring managers."],
    [RUNNING, 'The report is available once the interview is completed.'],
  ])('answers interview %i without a form', async (id, message) => {
    reportBackend(['HIRING_MANAGER'])
    renderApp(`/reports/${id}/decision`)

    expect(await screen.findByRole('alert')).toHaveTextContent(message)
    expect(screen.queryByRole('radio')).not.toBeInTheDocument()
  })

  test.each<ApplicationRole>(['HR', 'INTERVIEWER', 'TECHNICAL_ADMIN'])('is not open to %s, without asking the backend', async (role) => {
    const { requests } = reportBackend([role])
    renderApp(`/reports/${COMPLETED}/decision`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(requests.filter((request) => request.path.endsWith('/report'))).toHaveLength(0)
  })
})
