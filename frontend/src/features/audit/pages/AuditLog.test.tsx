import { screen, within } from '@testing-library/react'
import type { Location } from 'react-router'
import { describe, expect, test } from 'vitest'
import type { ApplicationRole } from '../../auth/types'
import { problemResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { startOfDay } from '../../../shared/format/date'
import { auditBackend, entries } from './auditTestBackend'

const LIST = '/api/v1/audit-logs'

function lastQuery(requests: { path: string; query: URLSearchParams }[]): URLSearchParams | undefined {
  return requests.filter((request) => request.path === LIST).at(-1)?.query
}

async function table() {
  return screen.findByRole('table', { name: /^Audit entries, \d+ in total$/ })
}

function rows(found: HTMLElement): HTMLElement[] {
  return within(found).getAllByRole('row').slice(1)
}

describe('audit log access', () => {
  test('offers "Audit log" to technical administrators', async () => {
    auditBackend(['TECHNICAL_ADMIN'])
    renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    expect(within(main).getByRole('link', { name: 'Audit log' })).toHaveAttribute('href', '/audit-log')
  })

  test.each<ApplicationRole>(['HR', 'INTERVIEWER', 'HIRING_MANAGER'])('neither offers nor shows it to %s', async (role) => {
    const { requests } = auditBackend([role])
    renderApp('/audit-log')

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    const main = screen.getByRole('navigation', { name: 'Main' })
    expect(within(main).queryByRole('link', { name: 'Audit log' })).not.toBeInTheDocument()
    expect(requests.filter((request) => request.path === LIST)).toHaveLength(0)
  })
})

describe('the audit log', () => {
  test('lists the entries newest first, with who, what, the record, the details and the request ID', async () => {
    const { requests } = auditBackend()
    renderApp('/audit-log')

    const found = await table()
    expect(screen.getByRole('heading', { level: 1, name: 'Audit log' })).toBeInTheDocument()
    const [question, updated, created, first] = rows(found)
    expect(within(question).getByRole('button', { name: 'Show only the entries of Ada Lovelace' })).toHaveTextContent('Ada Lovelace')
    expect(question).toHaveTextContent('Question updated')
    expect(within(question).getByRole('link', { name: 'Question 20' })).toHaveAttribute('href', '/questions/20')
    expect(question).toHaveTextContent('Changed: difficulty, tags')
    expect(question).toHaveTextContent('req-14')
    expect(within(within(question).getByRole('rowheader')).getByRole('time')).toHaveAttribute('dateTime', '2026-12-24T15:00:00Z')
    expect(updated).toHaveTextContent('Changed: phone, internal notes')
    // HR's records have no page for technical administrators
    expect(within(updated).queryByRole('link')).not.toBeInTheDocument()
    expect(updated).toHaveTextContent('Candidate 7')
    expect(within(created).getAllByText('None')).toHaveLength(1)
    expect(first).toHaveTextContent('The application')
    expect(within(first).queryByRole('button', { name: /^Show only the entries of/ })).not.toBeInTheDocument()
    expect(first).toHaveTextContent('Roles: TECHNICAL_ADMIN')
    expect(within(first).getAllByText('None')).toHaveLength(1)

    const query = lastQuery(requests)
    expect(query?.get('sort')).toBe('occurredAt')
    expect(query?.get('direction')).toBeNull()
    expect(query?.get('size')).toBe('20')
  })

  test('shows the entries oldest first on request', async () => {
    let location: Location | undefined
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log', { onLocation: (next) => (location = next) })
    await table()

    await user.selectOptions(screen.getByLabelText('Order'), 'Oldest first')

    expect(lastQuery(requests)?.get('direction')).toBe('ASC')
    expect(location?.search).toBe('?direction=ASC')
    expect(rows(await table())[0]).toHaveTextContent('First administrator created')
  })

  test('filters by action, grouped by record type, and by record type', async () => {
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log')
    await table()

    const action = screen.getByLabelText('Action')
    expect(within(action).getByRole('group', { name: 'Interview template' })).toBeInTheDocument()
    await user.selectOptions(action, 'Candidate created')
    expect(lastQuery(requests)?.get('action')).toBe('CANDIDATE_CREATED')
    expect(rows(await table())).toHaveLength(1)

    await user.selectOptions(action, 'All actions')
    await user.selectOptions(screen.getByLabelText('Record type'), 'Question')
    const query = lastQuery(requests)
    expect(query?.get('action')).toBeNull()
    expect(query?.get('entityType')).toBe('QUESTION')
    expect(rows(await table())).toHaveLength(1)
  })

  test('filters by whole days in the browser time zone, the end day included', async () => {
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log')
    await table()

    await user.type(screen.getByLabelText('From'), '2026-12-22')
    await user.type(screen.getByLabelText('To'), '2026-12-23')

    const query = lastQuery(requests)
    expect(query?.get('from')).toBe(startOfDay('2026-12-22'))
    expect(query?.get('to')).toBe(startOfDay('2026-12-24'))
  })

  test('asks nothing when the end date is before the start date', async () => {
    const { requests } = auditBackend()
    renderApp('/audit-log?from=2026-12-23&to=2026-12-22')

    expect(await screen.findByRole('alert')).toHaveTextContent('The end date is before the start date.')
    expect(requests.filter((request) => request.path === LIST)).toHaveLength(0)
  })

  test('keeps the chosen actor and record clearable while the date range is invalid', async () => {
    let location: Location | undefined
    auditBackend()
    const { user } = renderApp('/audit-log?actorUserId=2&entityType=CANDIDATE&entityId=7&from=2026-12-23&to=2026-12-22', {
      onLocation: (next) => (location = next),
    })

    expect(await screen.findByText(/Showing the entries of one user\./)).toBeInTheDocument()
    expect(screen.getByText(/Showing the history of Candidate 7\./)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Show everyone' }))
    await user.click(screen.getByRole('button', { name: 'Show every record' }))
    expect(location?.search).toBe('?from=2026-12-23&to=2026-12-22')
  })

  test('shows codes it does not know as they are', async () => {
    auditBackend(['TECHNICAL_ADMIN'], [{ ...entries()[0], action: 'SOMETHING_NEW', entityType: 'NEW_RECORD', entityId: 5 }])
    renderApp('/audit-log')

    const [row] = rows(await table())
    expect(row).toHaveTextContent('SOMETHING_NEW')
    expect(row).toHaveTextContent('NEW_RECORD 5')
    expect(within(row).queryByRole('link')).not.toBeInTheDocument()
  })

  test("shows only one user's entries, chosen from a row, until everyone is shown again", async () => {
    let location: Location | undefined
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log', { onLocation: (next) => (location = next) })
    const found = await table()

    await user.click(within(rows(found)[1]).getByRole('button', { name: 'Show only the entries of Grace Hopper' }))

    expect(lastQuery(requests)?.get('actorUserId')).toBe('2')
    expect(location?.search).toBe('?actorUserId=2')
    expect(await screen.findByText(/Showing the entries of Grace Hopper\./)).toBeInTheDocument()
    expect(rows(await table())).toHaveLength(2)
    expect(screen.queryByRole('button', { name: /^Show only the entries of/ })).not.toBeInTheDocument()

    await user.click(screen.getByRole('button', { name: 'Show everyone' }))
    expect(lastQuery(requests)?.get('actorUserId')).toBeNull()
    expect(rows(await table())).toHaveLength(4)
  })

  test("shows one record's history, chosen from a row; another record type drops it", async () => {
    let location: Location | undefined
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log?page=0', { onLocation: (next) => (location = next) })
    const found = await table()

    await user.click(within(rows(found)[1]).getByRole('button', { name: 'Show the history of Candidate 7' }))

    let query = lastQuery(requests)
    expect(query?.get('entityType')).toBe('CANDIDATE')
    expect(query?.get('entityId')).toBe('7')
    expect(await screen.findByText(/Showing the history of Candidate 7\./)).toBeInTheDocument()
    expect(screen.getByLabelText('Record type')).toHaveValue('CANDIDATE')
    expect(rows(await table())).toHaveLength(2)

    await user.selectOptions(screen.getByLabelText('Record type'), 'User')
    query = lastQuery(requests)
    expect(query?.get('entityType')).toBe('USER')
    expect(query?.get('entityId')).toBeNull()
    expect(location?.search).toBe('?entityType=USER')
    expect(screen.queryByText(/Showing the history of/)).not.toBeInTheDocument()
  })

  test('clears the record chosen from a row', async () => {
    const { requests } = auditBackend()
    const { user } = renderApp('/audit-log?entityType=QUESTION&entityId=20')

    expect(await screen.findByText(/Showing the history of Question 20\./)).toBeInTheDocument()
    await user.click(screen.getByRole('button', { name: 'Show every record' }))

    const query = lastQuery(requests)
    expect(query?.get('entityType')).toBeNull()
    expect(query?.get('entityId')).toBeNull()
    expect(rows(await table())).toHaveLength(4)
  })

  test('ignores a record ID without its type, and values from the address that are not allowed', async () => {
    const { requests } = auditBackend()
    renderApp('/audit-log?entityId=7&action=DROP&entityType=NOPE&actorUserId=x&from=yesterday&direction=DESC')
    await table()

    const query = lastQuery(requests)
    for (const name of ['entityId', 'action', 'entityType', 'actorUserId', 'from', 'direction']) {
      expect(query?.get(name)).toBeNull()
    }
  })

  test('says when the log is empty, when nothing matches, and when it cannot be loaded', async () => {
    auditBackend(['TECHNICAL_ADMIN'], [])
    const first = renderApp('/audit-log')
    expect(await screen.findByText('There are no audit entries yet.')).toBeInTheDocument()
    first.unmount()

    auditBackend()
    const second = renderApp('/audit-log?action=USER_DEACTIVATED')
    expect(await screen.findByText('No entries match the filters.')).toBeInTheDocument()
    second.unmount()

    auditBackend(['TECHNICAL_ADMIN'], entries(), (request) =>
      request.path === LIST ? problemResponse(500, 'Something went wrong.') : undefined,
    )
    renderApp('/audit-log')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
  })

  test('pages through the entries', async () => {
    const many = Array.from({ length: 25 }, (_, index) => ({
      ...entries()[2],
      id: 100 + index,
      occurredAt: new Date(Date.UTC(2026, 11, 1, 0, index)).toISOString(),
    }))
    const { requests } = auditBackend(['TECHNICAL_ADMIN'], many)
    const { user } = renderApp('/audit-log')
    expect(rows(await table())).toHaveLength(20)

    await user.click(screen.getByRole('button', { name: /next/i }))

    expect(lastQuery(requests)?.get('page')).toBe('1')
    expect(await screen.findByRole('table', { name: 'Audit entries, 25 in total' })).toBeInTheDocument()
  })
})
