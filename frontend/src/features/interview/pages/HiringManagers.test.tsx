import { screen, waitFor } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { problemResponse, staleVersionResponse } from '../../../test/fetchStub'
import { renderApp } from '../../../test/renderApp'
import { backend, CANCELLED, COMPLETED, HANA, OTTO, READY, RITA, SCHEDULED } from './interviewTestBackend'

/** The requests that change something; the refresh of the session at the start does not count. */
const writes = (requests: ReturnType<typeof backend>['allRequests']) =>
  requests.filter((request) => request.method !== 'GET' && request.path !== '/api/v1/auth/refresh')

describe('the hiring managers on the interview', () => {
  test('are listed, and a completed interview offers its report and the change of hiring managers only', async () => {
    backend()
    renderApp(`/interviews/${COMPLETED}`)

    expect(await screen.findByText('hana.lee@example.com')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'View report' })).toHaveAttribute('href', `/reports/${COMPLETED}`)
    expect(screen.getByRole('link', { name: 'Change hiring managers' })).toHaveAttribute('href', `/interviews/${COMPLETED}/hiring-managers`)
    expect(screen.queryByRole('link', { name: 'Change interviewers' })).not.toBeInTheDocument()
  })

  test('can be changed before completion, without a report yet', async () => {
    backend()
    renderApp(`/interviews/${SCHEDULED}`)

    expect(await screen.findByRole('link', { name: 'Change hiring managers' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change interviewers' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'View report' })).not.toBeInTheDocument()
  })

  test('cannot be changed on a cancelled interview', async () => {
    backend()
    const { unmount } = renderApp(`/interviews/${CANCELLED}`)

    expect(await screen.findByText('Cancelled interviews cannot be changed.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Change hiring managers' })).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'View report' })).not.toBeInTheDocument()
    unmount()

    renderApp(`/interviews/${CANCELLED}/hiring-managers`)
    expect(await screen.findByText('The hiring managers of a cancelled interview cannot be changed.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save' })).not.toBeInTheDocument()
  })
})

describe('changing the hiring managers', () => {
  test('keeps an unavailable hiring manager listed until removed, and saves the complete list of a completed interview', async () => {
    const { stored, allRequests } = backend()
    const completed = stored.get(COMPLETED)
    if (completed) {
      stored.set(COMPLETED, { ...completed, hiringManagers: [HANA, RITA] })
    }
    const { user } = renderApp(`/interviews/${COMPLETED}/hiring-managers`)

    const rita = await screen.findByRole('checkbox', { name: 'Rita Moreno (rita.moreno@example.com), no longer available' })
    expect(rita).toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Hana Lee/ })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: /Hana Lee/ })).toHaveAccessibleDescription(/At most 5, or none\. 2 chosen\./)
    await user.click(rita)
    await user.click(screen.getByRole('checkbox', { name: /Otto Brandt/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The hiring managers have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].path).toBe(`/api/v1/interviews/${COMPLETED}/hiring-managers`)
    expect(writes(allRequests)[0].body).toEqual({ hiringManagerIds: [HANA.id, OTTO.id], version: 3 })
    expect(await screen.findByText('otto.brandt@example.com')).toBeInTheDocument()
    expect(screen.queryByText(/Rita Moreno/)).not.toBeInTheDocument()
  })

  test('removes every hiring manager', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(`/interviews/${COMPLETED}/hiring-managers`)

    await user.click(await screen.findByRole('checkbox', { name: /Hana Lee/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('The hiring managers have been saved.')).toBeInTheDocument()
    expect(writes(allRequests)[0].body).toEqual({ hiringManagerIds: [], version: 3 })
  })

  test('keeps at most five, without asking the backend', async () => {
    const { allRequests } = backend()
    const { user } = renderApp(`/interviews/${READY}/hiring-managers`)

    for (const name of ['Hana Lee', 'Otto Brandt', 'Lena Fischer', 'Max Keller', 'Nora Quinn', 'Paul Young']) {
      await user.click(await screen.findByRole('checkbox', { name: new RegExp(name) }))
    }
    await user.click(screen.getByRole('button', { name: 'Save' }))

    expect(screen.getByRole('checkbox', { name: /Hana Lee/ })).toHaveAccessibleDescription(/Choose at most 5 hiring managers\./)
    expect(writes(allRequests)).toHaveLength(0)
  })

  test("shows the backend's refusal on the list", async () => {
    backend(['HR'], (request) =>
      request.method === 'PUT'
        ? problemResponse(400, 'Invalid request.', [{ field: 'hiringManagerIds[0]', message: 'must refer to an active user with the HIRING_MANAGER role' }])
        : undefined,
    )
    const { user } = renderApp(`/interviews/${READY}/hiring-managers`)

    await user.click(await screen.findByRole('checkbox', { name: /Otto Brandt/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() =>
      expect(screen.getByRole('checkbox', { name: /Otto Brandt/ })).toHaveAccessibleDescription(/must refer to an active user with the HIRING_MANAGER role/),
    )
  })

  test('offers the latest version after a conflict', async () => {
    const { stored } = backend(['HR'], (request) => (request.method === 'PUT' ? staleVersionResponse() : undefined))
    const { user } = renderApp(`/interviews/${READY}/hiring-managers`)

    await user.click(await screen.findByRole('checkbox', { name: /Hana Lee/ }))
    await user.click(screen.getByRole('button', { name: 'Save' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Someone else changed this item')
    const current = stored.get(READY)
    if (current) {
      stored.set(READY, { ...current, hiringManagers: [OTTO], version: 3 })
    }
    await user.click(screen.getByRole('button', { name: 'Load the latest version' }))

    await waitFor(() => expect(screen.getByRole('checkbox', { name: /Otto Brandt/ })).toBeChecked())
    expect(screen.getByRole('checkbox', { name: /Hana Lee/ })).not.toBeChecked()
  })

  test('does not save while the hiring managers cannot be loaded', async () => {
    const { allRequests } = backend(['HR'], (request) => (request.path.endsWith('/hiring-manager-options') ? problemResponse(500, 'Internal details') : undefined))
    renderApp(`/interviews/${READY}/hiring-managers`)

    expect(await screen.findByRole('alert')).toHaveTextContent('Something went wrong on the server. Try again later.')
    expect(screen.getByRole('button', { name: 'Save' })).toBeDisabled()
    expect(writes(allRequests)).toHaveLength(0)
  })

  test('is HR only', async () => {
    const { allRequests } = backend(['HIRING_MANAGER'])
    renderApp(`/interviews/${COMPLETED}/hiring-managers`)

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(allRequests.filter((request) => request.path.startsWith('/api/v1/interviews'))).toHaveLength(0)
  })
})
