import { fireEvent, screen, waitFor, within } from '@testing-library/react'
import { describe, expect, test, vi } from 'vitest'
import { problemResponse, staleVersionResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { fromLocalInput, timeErrors, timeToSend, toLocalInput } from '../types'
import {
  ANA,
  backend,
  BEN,
  CHEN,
  COMPLETED,
  DANA,
  EMMA,
  JONAS,
  LATER,
  MARIA,
  NEW_APPLICATION,
  ON_HOLD_APPLICATION,
  PRIYA,
  READY,
  SCHEDULED,
  SOFIA,
} from './interviewTestBackend'

const CREATE = `/candidates/${EMMA.id}/applications/${NEW_APPLICATION}/interviews/new`

/** A `datetime-local` value; user-event cannot type into one, so the value is set as the browser would. */
function setTime(value: string) {
  fireEvent.change(screen.getByLabelText(/^Time/), { target: { value } })
}

/** The requests that change something; the refresh of the session at the start does not count. */
const writes = (requests: ReturnType<typeof backend>['allRequests']) =>
  requests.filter((request) => request.method !== 'GET' && request.path !== '/api/v1/auth/refresh')

describe('scheduling an interview', () => {
  test('is HR only, without requests for other roles', async () => {
    const { allRequests } = backend(['INTERVIEWER'])
    renderApp(CREATE)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(allRequests.filter((request) => request.path !== '/api/v1/auth/refresh')).toHaveLength(0)
  })

  test('creates a draft with the time as an instant, the duration and the interviewers, and opens it', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(CREATE)

    expect(await screen.findByRole('heading', { name: 'Schedule interview' })).toBeInTheDocument()
    expect(screen.getByText('Emma Clarke')).toBeInTheDocument()
    expect(screen.getByText('Senior Software Developer')).toBeInTheDocument()
    const template = await screen.findByLabelText('Interview template')
    const duration = screen.getByLabelText('Duration in minutes')
    // The duration follows the template until it is typed
    await user.selectOptions(template, 'Technical Screening (60 minutes)')
    expect(duration).toHaveValue(60)
    await user.selectOptions(template, 'Senior Developer (90 minutes)')
    expect(duration).toHaveValue(90)
    await user.clear(duration)
    await user.type(duration, '75')
    await user.selectOptions(template, 'Technical Screening (60 minutes)')
    expect(duration).toHaveValue(75)
    expect(screen.getByLabelText(/^Time/)).toHaveAccessibleDescription(new RegExp(`Your time zone: ${Intl.DateTimeFormat().resolvedOptions().timeZone}\\.`))
    setTime('2099-06-01T10:15')
    await user.click(screen.getByRole('checkbox', { name: /Ana Costa/ }))
    await user.click(screen.getByRole('checkbox', { name: /Jonas Berg/ }))
    await user.click(screen.getByRole('button', { name: 'Create draft' }))

    expect(await screen.findByRole('heading', { name: 'Interview with Emma Clarke' })).toBeInTheDocument()
    expect(screen.getByText(/The interview has been created as a draft\./)).toBeInTheDocument()
    expect(screen.getByText('Draft')).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toEqual({
      candidateApplicationId: NEW_APPLICATION,
      interviewTemplateId: 601,
      scheduledAt: new Date(2099, 5, 1, 10, 15).toISOString(),
      durationMinutes: 75,
      interviewerIds: [ANA.id, JONAS.id],
    })
  })

  test('creates a draft without a time or interviewers', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(CREATE)

    await user.selectOptions(await screen.findByLabelText('Interview template'), 'Senior Developer (90 minutes)')
    await user.click(screen.getByRole('button', { name: 'Create draft' }))

    expect(await screen.findByRole('heading', { name: 'Interview with Emma Clarke' })).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toMatchObject({ scheduledAt: null, durationMinutes: 90, interviewerIds: [] })
  })

  test("checks the backend's rules before sending", async () => {
    const { allRequests } = backend()
    const { user } = renderApp(CREATE)

    await screen.findByLabelText('Interview template')
    setTime('2020-01-01T10:00')
    await user.type(screen.getByLabelText('Duration in minutes'), '10')
    for (const interviewer of [JONAS, PRIYA, ANA, BEN, CHEN, DANA]) {
      await user.click(screen.getByRole('checkbox', { name: new RegExp(interviewer.lastName) }))
    }
    await user.click(screen.getByRole('button', { name: 'Create draft' }))

    expect(screen.getByLabelText('Interview template')).toHaveAccessibleDescription(/Choose an interview template\./)
    expect(screen.getByLabelText(/^Time/)).toHaveAccessibleDescription(/Choose a time in the future\./)
    expect(screen.getByLabelText('Duration in minutes')).toHaveAccessibleDescription(/Enter a whole number of minutes from 15 to 480\./)
    expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).toHaveAccessibleDescription(/Choose at most 5 interviewers\./)
    expect(writes(allRequests)).toHaveLength(0)
  })

  test("shows the backend's field errors on the fields", async () => {
    backend(['HR'], (request) =>
      request.method === 'POST'
        ? problemResponse(400, 'Invalid request.', [{ field: 'interviewerIds[0]', message: 'must refer to an active user with the INTERVIEWER role' }])
        : undefined,
    )
    const { user } = renderApp(CREATE)

    await user.selectOptions(await screen.findByLabelText('Interview template'), 'Senior Developer (90 minutes)')
    await user.click(screen.getByRole('checkbox', { name: /Priya Nair/ }))
    await user.click(screen.getByRole('button', { name: 'Create draft' }))

    await waitFor(() =>
      expect(screen.getByRole('checkbox', { name: /Priya Nair/ })).toHaveAccessibleDescription(/must refer to an active user with the INTERVIEWER role/),
    )
  })

  test("shows the backend's reason when it refuses", async () => {
    const reason = 'The application is on hold or closed. Interviews are only for applications that are new or in process.'
    backend(['HR'], (request) => (request.method === 'POST' ? problemResponse(409, reason) : undefined))
    const { user } = renderApp(CREATE)

    await user.selectOptions(await screen.findByLabelText('Interview template'), 'Senior Developer (90 minutes)')
    await user.click(screen.getByRole('button', { name: 'Create draft' }))

    expect(await screen.findByRole('alert')).toHaveTextContent(reason)
  })

  test('offers no form for an application on hold, nor for an unknown one', async () => {
    const { allRequests } = backend()
    renderApp(`/candidates/${MARIA.id}/applications/${ON_HOLD_APPLICATION}/interviews/new`)

    expect(await screen.findByText(/This application is on hold or closed\./)).toBeInTheDocument()
    expect(screen.queryByLabelText('Interview template')).not.toBeInTheDocument()
    expect(allRequests.some((request) => request.path.endsWith('/template-options'))).toBe(false)
  })

  test("says when the application is not the candidate's", async () => {
    backend()
    renderApp(`/candidates/${MARIA.id}/applications/${NEW_APPLICATION}/interviews/new`)

    expect(await screen.findByRole('alert')).toHaveTextContent('This application was not found for Maria Jensen.')
  })

  test('says when the candidate cannot be loaded', async () => {
    backend(['HR'], (request) => (request.path.startsWith('/api/v1/candidates/') ? problemResponse(500, 'Internal details') : undefined))
    renderApp(CREATE)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.queryByLabelText('Interview template')).not.toBeInTheDocument()
  })

  test('waits for the interviewers before saving, and says when they cannot be loaded', async () => {
    backend(['HR'], (request) => (request.path.endsWith('/interviewer-options') ? problemResponse(500, 'Internal details') : undefined))
    renderApp(CREATE)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.getByRole('button', { name: 'Try again' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Create draft' })).toBeDisabled()
  })

  test('says when the role has no active template', async () => {
    backend(['HR'], (request) => (request.path.endsWith('/template-options') ? new Response('[]', { status: 200, headers: { 'Content-Type': 'application/json' } }) : undefined))
    renderApp(CREATE)

    expect(await screen.findByText(/There is no active interview template for this role\./)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Create draft' })).not.toBeInTheDocument()
  })

  test('leaves at once without changes', async () => {
    backend()
    const paths: string[] = []
    const { user } = renderApp(CREATE, { onLocation: (location) => paths.push(location.pathname) })

    await user.click(await screen.findByRole('button', { name: 'Cancel' }))
    await waitFor(() => expect(paths.at(-1)).toBe(`/candidates/${EMMA.id}`))
    expect(screen.queryByRole('dialog')).not.toBeInTheDocument()
  })

  test('keeps the changes when the user goes on editing', async () => {
    backend()
    const paths: string[] = []
    const { user } = renderApp(CREATE, { onLocation: (location) => paths.push(location.pathname) })

    await user.selectOptions(await screen.findByLabelText('Interview template'), 'Senior Developer (90 minutes)')
    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    const dialog = screen.getByRole('dialog', { name: 'Discard your changes?' })
    await user.click(within(dialog).getByRole('button', { name: 'Keep editing' }))
    expect(screen.getByLabelText('Interview template')).toHaveDisplayValue('Senior Developer (90 minutes)')

    await user.click(screen.getByRole('button', { name: 'Cancel' }))
    expect(paths.at(-1)).toBe(CREATE)
    await user.click(within(screen.getByRole('dialog')).getByRole('button', { name: 'Discard changes' }))
    await waitFor(() => expect(paths.at(-1)).toBe(`/candidates/${EMMA.id}`))
  })
})

describe('editing the time', () => {
  test('is offered for drafts and scheduled interviews only', async () => {
    backend()
    const { unmount } = renderApp(`/interviews/${SCHEDULED}`)

    expect(await screen.findByRole('link', { name: 'Edit time' })).toHaveAttribute('href', `/interviews/${SCHEDULED}/edit`)
    expect(screen.getByRole('link', { name: 'Change interviewers' })).toHaveAttribute('href', `/interviews/${SCHEDULED}/interviewers`)
    unmount()

    renderApp(`/interviews/${COMPLETED}`)
    expect(await screen.findByText('The time, the interviewers and the status of a completed interview cannot be changed.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Edit time' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Change interviewers' })).not.toBeInTheDocument()
  })

  test('saves a new time and duration with the version', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(`/interviews/${SCHEDULED}/edit`)

    const time = await screen.findByLabelText('Time')
    expect(time).toHaveValue(toLocalInput(LATER))
    expect(screen.getByLabelText('Duration in minutes')).toHaveValue(90)
    setTime('2099-07-08T14:45')
    await user.clear(screen.getByLabelText('Duration in minutes'))
    await user.type(screen.getByLabelText('Duration in minutes'), '120')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The time and duration have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].path).toBe(`/api/v1/interviews/${SCHEDULED}`)
    expect(writes(allRequests)[0].body).toEqual({ scheduledAt: new Date(2099, 6, 8, 14, 45).toISOString(), durationMinutes: 120, version: 1 })
    expect(await screen.findByText('120 minutes')).toBeInTheDocument()
  })

  test('sends an unchanged time exactly, even when it has passed', async () => {
    const passed = '2025-06-02T08:00:30Z'
    const { stored, allRequests } = backend()
    const current = stored.get(SCHEDULED)
    if (current) {
      stored.set(SCHEDULED, { ...current, scheduledAt: passed })
    }
    const { user } = renderApp(`/interviews/${SCHEDULED}/edit`)

    await user.clear(await screen.findByLabelText('Duration in minutes'))
    await user.type(screen.getByLabelText('Duration in minutes'), '60')
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The time and duration have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toEqual({ scheduledAt: passed, durationMinutes: 60, version: 1 })
  })

  test('clears the time of a draft, but not of a scheduled interview', async () => {
    const { allRequests } = backend()
    const { user, unmount } = renderApp(`/interviews/${SCHEDULED}/edit`)

    fireEvent.change(await screen.findByLabelText('Time'), { target: { value: '' } })
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByLabelText('Time')).toHaveAccessibleDescription(/A scheduled interview needs a time\./)
    expect(writes(allRequests)).toHaveLength(0)
    unmount()

    renderApp(`/interviews/${READY}/edit`)
    fireEvent.change(await screen.findByLabelText('Time (optional)'), { target: { value: '' } })
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('The time and duration have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toEqual({ scheduledAt: null, durationMinutes: 60, version: 0 })
    expect(await screen.findAllByText('Not planned yet')).toHaveLength(1)
  })

  test('offers the latest version after a conflict and starts again with it', async () => {
    let stale = true
    const { stored, allRequests } = backend(['HR'], (request) => {
      if (request.method === 'PUT' && stale) {
        stale = false
        return staleVersionResponse()
      }
      return undefined
    })
    const { user } = renderApp(`/interviews/${SCHEDULED}/edit`)

    await user.clear(await screen.findByLabelText('Duration in minutes'))
    await user.type(screen.getByLabelText('Duration in minutes'), '100')
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    const current = stored.get(SCHEDULED)
    if (current) {
      stored.set(SCHEDULED, { ...current, durationMinutes: 45, version: 5 })
    }
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByLabelText('Duration in minutes')).toHaveValue(45))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByText('The time and duration have been saved.')).toBeInTheDocument()
    expect(writes(allRequests).at(-1)?.body).toMatchObject({ durationMinutes: 45, version: 5 })
  })

  test('offers no form for final interviews', async () => {
    backend()
    renderApp(`/interviews/${COMPLETED}/edit`)

    expect(await screen.findByText('Only draft and scheduled interviews can be changed.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  })
})

describe('changing the interviewers', () => {
  test('keeps an unavailable interviewer listed until removed, and saves the complete list', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(`/interviews/${SCHEDULED}/interviewers`)

    const sofia = await screen.findByRole('checkbox', { name: 'Sofia Marin (sofia.marin@example.com), no longer available' })
    expect(sofia).toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Priya Nair/ })).not.toBeChecked()
    await user.click(sofia)
    await user.click(screen.getByRole('checkbox', { name: /Priya Nair/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The interviewers have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].path).toBe(`/api/v1/interviews/${SCHEDULED}/interviewers`)
    expect(writes(allRequests)[0].body).toEqual({ interviewerIds: [JONAS.id, PRIYA.id], version: 1 })
    expect(screen.queryByText(/Sofia Marin/)).not.toBeInTheDocument()
  })

  test('keeps at least one interviewer on a scheduled interview and at most five', async () => {
    const { allRequests } = backend()
    const { user, unmount } = renderApp(`/interviews/${SCHEDULED}/interviewers`)

    await user.click(await screen.findByRole('checkbox', { name: /Jonas Berg/ }))
    await user.click(screen.getByRole('checkbox', { name: /Sofia Marin/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).toHaveAccessibleDescription(/A scheduled interview needs at least one interviewer\./)
    unmount()

    renderApp(`/interviews/${READY}/interviewers`)
    for (const interviewer of [JONAS, ANA, BEN, CHEN, DANA]) {
      await user.click(await screen.findByRole('checkbox', { name: new RegExp(interviewer.lastName) }))
    }
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).toHaveAccessibleDescription(/Choose at most 5 interviewers\./)
    expect(writes(allRequests)).toHaveLength(0)
  })

  test('removes every interviewer of a draft', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(`/interviews/${READY}/interviewers`)

    await user.click(await screen.findByRole('checkbox', { name: /Priya Nair/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The interviewers have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toEqual({ interviewerIds: [], version: 0 })
  })

  test('does not save while the interviewers cannot be loaded', async () => {
    const { allRequests } = backend(['HR'], (request) => (request.path.endsWith('/interviewer-options') ? problemResponse(500, 'Internal details') : undefined))
    renderApp(`/interviews/${SCHEDULED}/interviewers`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    expect(writes(allRequests)).toHaveLength(0)
  })

  test("shows the backend's refusal on the list", async () => {
    backend(['HR'], (request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'Invalid request.', [{ field: 'interviewerIds[1]', message: 'must refer to an active user with the INTERVIEWER role' }])
        : undefined,
    )
    const { user } = renderApp(`/interviews/${READY}/interviewers`)

    await user.click(await screen.findByRole('checkbox', { name: /Jonas Berg/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() =>
      expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).toHaveAccessibleDescription(/must refer to an active user with the INTERVIEWER role/),
    )
  })

  test('offers the latest version after a conflict', async () => {
    const { stored } = backend(['HR'], (request) => (request.method === 'PUT' ? staleVersionResponse() : undefined))
    const { user } = renderApp(`/interviews/${READY}/interviewers`)

    await user.click(await screen.findByRole('checkbox', { name: /Jonas Berg/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    const current = stored.get(READY)
    if (current) {
      stored.set(READY, { ...current, interviewers: [ANA], version: 3 })
    }
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByRole('checkbox', { name: /Ana Costa/ })).toBeChecked())
    expect(screen.getByRole('checkbox', { name: /Jonas Berg/ })).not.toBeChecked()
  })

  test('offers no form for final interviews', async () => {
    backend()
    renderApp(`/interviews/${COMPLETED}/interviewers`)

    expect(await screen.findByText('Only draft and scheduled interviews can be changed.')).toBeInTheDocument()
  })

  test('marks only the unavailable interviewers', async () => {
    backend()
    renderApp(`/interviews/${SCHEDULED}/interviewers`)

    await screen.findByRole('checkbox', { name: /Jonas Berg/ })
    const marked = screen.getAllByRole('checkbox').filter((box) => /no longer available/.test(box.parentElement?.textContent ?? ''))
    expect(marked.map((box) => box.getAttribute('value'))).toEqual([String(SOFIA.id)])
  })
})

/** Runs with the browser in a fixed time zone; Node reads `TZ` again when it changes. */
function inTimeZone(zone: string, check: () => void) {
  vi.stubEnv('TZ', zone)
  try {
    check()
  } finally {
    vi.unstubAllEnvs()
  }
}

describe('local times', () => {
  test.each([
    // Clocks forward at 02:00 (Copenhagen 29 March 2026, New York 8 March 2026): 02:30 does not exist
    ['Europe/Copenhagen', '2026-03-29T02:30', null],
    ['Europe/Copenhagen', '2026-03-29T03:30', '2026-03-29T01:30:00.000Z'],
    ['Europe/Copenhagen', '2026-03-29T01:30', '2026-03-29T00:30:00.000Z'],
    // Clocks back at 03:00 (Copenhagen 25 October 2026): 02:30 happens twice; the first one is taken
    ['Europe/Copenhagen', '2026-10-25T02:30', '2026-10-25T00:30:00.000Z'],
    ['America/New_York', '2026-03-08T02:30', null],
    ['America/New_York', '2026-03-08T03:30', '2026-03-08T07:30:00.000Z'],
    ['America/New_York', '2026-02-31T10:00', null],
  ])('reads %s %s as %s', (zone, value, expected) => {
    inTimeZone(zone, () => {
      expect(fromLocalInput(value)).toBe(expected)
      if (expected !== null) {
        expect(toLocalInput(expected)).toBe(value)
      }
    })
  })

  test('says when a time does not exist because the clocks change', () => {
    inTimeZone('Europe/Copenhagen', () => {
      const now = Date.parse('2026-01-01T00:00:00Z')
      expect(timeErrors({ time: '2026-03-29T02:30', duration: '60' }, null, false, now)).toEqual({
        scheduledAt: 'This time does not exist in your time zone because the clocks change. Choose another time.',
      })
      expect(timeErrors({ time: '2026-03-29', duration: '60' }, null, false, now)).toEqual({ scheduledAt: 'Enter a date and time.' })
    })
  })

  test('converts between instants and the field in the browser time zone', () => {
    const instant = new Date(2099, 2, 4, 9, 30).toISOString()
    expect(toLocalInput(instant)).toBe('2099-03-04T09:30')
    expect(fromLocalInput('2099-03-04T09:30')).toBe(instant)
    expect(toLocalInput(null)).toBe('')
    expect(['', '2099-03-04', '2099-03-04 09:30', '0099-03-04T09:30', 'x'].map(fromLocalInput)).toEqual([null, null, null, null, null])
  })

  test('sends an unchanged time as it was and checks a changed one', () => {
    const now = Date.parse('2026-12-22T12:00:00Z')
    const passed = '2026-12-01T08:00:30Z'
    const unchanged = { time: toLocalInput(passed), duration: '60' }
    expect(timeToSend(unchanged, passed)).toBe(passed)
    expect(timeErrors(unchanged, passed, true, now)).toEqual({})
    expect(timeErrors({ time: toLocalInput('2026-12-02T08:00:00Z'), duration: '60' }, passed, true, now)).toEqual({ scheduledAt: 'Choose a time in the future.' })
    expect(timeErrors({ time: '', duration: '60' }, passed, false, now)).toEqual({})
    expect(timeErrors({ time: '', duration: '481' }, null, true, now)).toEqual({
      scheduledAt: 'A scheduled interview needs a time.',
      durationMinutes: 'Enter a whole number of minutes from 15 to 480.',
    })
    expect(['15', '480', ' 90 '].map((duration) => timeErrors({ time: '', duration }, null, false, now))).toEqual([{}, {}, {}])
    expect(['14', '60.5', '', 'abc'].every((duration) => 'durationMinutes' in timeErrors({ time: '', duration }, null, false, now))).toBe(true)
  })
})
