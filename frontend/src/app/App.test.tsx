import { render, screen } from '@testing-library/react'
import { describe, expect, test, vi } from 'vitest'
import { jsonResponse, stubFetch } from '../test/fetchStub'
import { page, tokens } from '../test/fixtures'
import { renderApp } from '../test/renderApp'
import type { ApplicationRole } from '../features/auth/types'
import { ErrorBoundary } from './ErrorBoundary'
import { navigationFor, type NavigationItem } from './navigation'

function loggedInAs(roles: ApplicationRole[]) {
  return stubFetch((request) =>
    request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens('token-1', { roles })) : jsonResponse(200, page([])),
  )
}

describe('navigation', () => {
  const items: NavigationItem[] = [
    { to: '/levels', label: 'Levels', roles: ['HR', 'TECHNICAL_ADMIN'] },
    { to: '/users', label: 'Users', roles: ['TECHNICAL_ADMIN'] },
  ]

  test('shows only the areas of the user roles', () => {
    expect(navigationFor(['HR'], items).map((item) => item.label)).toEqual(['Levels'])
    expect(navigationFor(['TECHNICAL_ADMIN'], items).map((item) => item.label)).toEqual(['Levels', 'Users'])
    expect(navigationFor(['INTERVIEWER'], items)).toEqual([])
    expect(navigationFor([], items)).toEqual([])
  })

  test('the home page shows the user, the roles and the areas', async () => {
    loggedInAs(['HR', 'TECHNICAL_ADMIN'])

    renderApp('/')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
    expect(screen.getByText('Your roles: HR, Technical administrator')).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Main' })).toHaveTextContent('Seniority levels')
    expect(screen.getByText('Ada Lovelace')).toBeInTheDocument()
  })

  test('moves the focus to the heading of the new page', async () => {
    loggedInAs(['HR'])
    const { user } = renderApp('/')

    const main = await screen.findByRole('navigation', { name: 'Main' })
    await user.click(main.querySelector('a') as HTMLAnchorElement)

    expect(await screen.findByRole('heading', { name: 'Seniority levels' })).toHaveFocus()
  })

  test('shows a page for unknown addresses', async () => {
    loggedInAs(['HR'])

    renderApp('/no-such-page')

    expect(await screen.findByRole('heading', { name: 'Page not found' })).toBeInTheDocument()
  })

  test('a user without application roles gets the no-access page', async () => {
    const { requests } = loggedInAs([])

    renderApp('/seniority-levels')

    expect(await screen.findByRole('heading', { name: 'No access' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()
    expect(requests.some((request) => request.path === '/api/v1/seniority-levels')).toBe(false)
  })

  test('the logged-in user does not see the login page', async () => {
    loggedInAs(['HR'])

    renderApp('/login')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
  })
})

describe('ErrorBoundary', () => {
  test('replaces a page that fails to render', () => {
    vi.spyOn(console, 'error').mockImplementation(() => {})
    function Broken(): never {
      throw new Error('broken')
    }

    render(
      <ErrorBoundary>
        <Broken />
      </ErrorBoundary>,
    )

    expect(screen.getByRole('alert')).toHaveTextContent('Something went wrong')
    expect(screen.getByRole('button', { name: 'Reload the page' })).toBeInTheDocument()
  })
})
