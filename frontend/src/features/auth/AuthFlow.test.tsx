import { screen, waitFor } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { jsonResponse, networkFailure, problemResponse, stubFetch, type RecordedRequest } from '../../test/fetchStub'
import { page, seniorityLevel, tokens } from '../../test/fixtures'
import { renderApp } from '../../test/renderApp'

const LOGIN_ENDED = () => problemResponse(401, 'Your login has ended. Log in again.')

function count(requests: RecordedRequest[], path: string): number {
  return requests.filter((request) => request.path === path).length
}

describe('page load', () => {
  test('restores the login with the refresh cookie and shows the requested page', async () => {
    const { requests } = stubFetch((request) =>
      request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens()) : jsonResponse(200, page([seniorityLevel()])),
    )

    renderApp('/seniority-levels')

    expect(await screen.findByRole('heading', { name: 'Seniority levels' })).toBeInTheDocument()
    expect(await screen.findByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
    const list = requests.find((request) => request.path === '/api/v1/seniority-levels')
    expect(list?.headers.get('Authorization')).toBe('Bearer token-1')
    expect(count(requests, '/api/v1/auth/refresh')).toBe(1)
  })

  test('shows the login page without a valid cookie, then returns to the requested page', async () => {
    const { requests } = stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          return LOGIN_ENDED()
        case '/api/v1/auth/login':
          return jsonResponse(200, tokens())
        default:
          return jsonResponse(200, page([seniorityLevel()]))
      }
    })
    const { user } = renderApp('/seniority-levels?search=sen')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'Seniority levels' })).toBeInTheDocument()
    expect(requests.find((request) => request.path === '/api/v1/auth/login')?.body).toEqual({
      email: 'ada@example.com',
      password: 'correct horse battery',
    })
    expect(requests.at(-1)?.query.get('search')).toBe('sen')
  })

  test('offers to try again when the server cannot be reached', async () => {
    let reachable = false
    stubFetch((request) => {
      if (!reachable) {
        networkFailure()
      }
      return request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens()) : jsonResponse(200, page([]))
    })
    const { user } = renderApp('/')

    expect(await screen.findByRole('alert')).toHaveTextContent('The server cannot be reached.')
    reachable = true
    await user.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
  })
})

describe('login', () => {
  test('shows the same message for every rejected login', async () => {
    stubFetch((request) =>
      request.path === '/api/v1/auth/login' ? problemResponse(401, 'Invalid email or password.') : LOGIN_ENDED(),
    )
    const { user } = renderApp('/login')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'wrong password')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Invalid email or password.')
    expect(screen.getByLabelText('Password')).toHaveValue('wrong password')
  })

  test('asks for missing values without calling the server', async () => {
    const { requests } = stubFetch(LOGIN_ENDED)
    const { user } = renderApp('/login')

    await user.click(await screen.findByRole('button', { name: 'Log in' }))

    expect(screen.getByLabelText('Email')).toHaveAccessibleDescription('Enter your email address.')
    expect(screen.getByLabelText('Password')).toHaveAccessibleDescription('Enter your password.')
    expect(count(requests, '/api/v1/auth/login')).toBe(0)
  })

  test('shows field errors from the server', async () => {
    stubFetch((request) =>
      request.path === '/api/v1/auth/login'
        ? problemResponse(400, 'The request contains invalid data.', [{ field: 'email', message: 'size must be at most 254' }])
        : LOGIN_ENDED(),
    )
    const { user } = renderApp('/login')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'x')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByText('size must be at most 254')).toBeInTheDocument()
    expect(screen.getByLabelText('Email')).toHaveAttribute('aria-invalid', 'true')
  })
})

describe('temporary password', () => {
  test('allows only the password change, then the user can work', async () => {
    const { requests } = stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          return jsonResponse(200, tokens('temporary', { roles: [], mustChangePassword: true }))
        case '/api/v1/me/password':
          return jsonResponse(200, tokens('token-2', { roles: ['HR'] }))
        default:
          return jsonResponse(200, page([]))
      }
    })
    const { user } = renderApp('/seniority-levels')

    expect(await screen.findByRole('heading', { name: 'Change password' })).toBeInTheDocument()
    expect(screen.getByText(/set by an administrator/)).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()
    expect(count(requests, '/api/v1/seniority-levels')).toBe(0)

    await user.type(screen.getByLabelText('Current password'), 'temporary password')
    await user.type(screen.getByLabelText(/^New password/), 'a brand new password')
    await user.type(screen.getByLabelText('Repeat the new password'), 'a brand new password')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
    expect(screen.getByRole('navigation', { name: 'Main' })).toBeInTheDocument()
    const change = requests.find((request) => request.path === '/api/v1/me/password')
    expect(change?.headers.get('Authorization')).toBe('Bearer temporary')
    expect(change?.body).toEqual({ currentPassword: 'temporary password', newPassword: 'a brand new password' })
  })
})

describe('password change', () => {
  test('checks the new password before calling the server', async () => {
    const { requests } = stubFetch(() => jsonResponse(200, tokens()))
    const { user } = renderApp('/change-password')

    await user.type(await screen.findByLabelText(/^New password/), 'too short')
    await user.type(screen.getByLabelText('Repeat the new password'), 'different')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    expect(screen.getByLabelText('Current password')).toHaveAccessibleDescription('Enter your current password.')
    expect(screen.getByLabelText(/^New password/)).toHaveAccessibleDescription(/Use 12 to 64 characters\./)
    expect(screen.getByLabelText('Repeat the new password')).toHaveAccessibleDescription('The passwords do not match.')
    expect(count(requests, '/api/v1/me/password')).toBe(0)
  })

  test('shows a wrong current password next to the field, and confirms a successful change', async () => {
    let wrong = true
    stubFetch((request) => {
      if (request.path === '/api/v1/me/password' && wrong) {
        return problemResponse(400, 'The request contains invalid data.', [{ field: 'currentPassword', message: 'is not correct' }])
      }
      return jsonResponse(200, tokens())
    })
    const { user } = renderApp('/change-password')

    await user.type(await screen.findByLabelText('Current password'), 'wrong password')
    await user.type(screen.getByLabelText(/^New password/), 'a brand new password')
    await user.type(screen.getByLabelText('Repeat the new password'), 'a brand new password')
    await user.click(screen.getByRole('button', { name: 'Change password' }))
    expect(await screen.findByText('is not correct')).toBeInTheDocument()
    expect(screen.getByLabelText('Current password')).toHaveAttribute('aria-invalid', 'true')

    wrong = false
    await user.click(screen.getByRole('button', { name: 'Change password' }))
    expect(await screen.findByText(/^Your password has been changed\./)).toHaveAttribute('role', 'status')
    expect(screen.getByLabelText('Current password')).toHaveValue('')
  })
})

describe('during a session', () => {
  test('refreshes an expired access token and repeats the request', async () => {
    let refreshes = 0
    const { requests } = stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        return jsonResponse(200, tokens(`token-${refreshes}`))
      }
      return request.headers.get('Authorization') === 'Bearer token-2'
        ? jsonResponse(200, page([seniorityLevel()]))
        : problemResponse(401, 'Authentication is required.')
    })

    renderApp('/seniority-levels')

    expect(await screen.findByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
    expect(refreshes).toBe(2)
    expect(count(requests, '/api/v1/seniority-levels')).toBe(2)
  })

  test('shows the login page when the login has ended', async () => {
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        return refreshes === 1 ? jsonResponse(200, tokens()) : LOGIN_ENDED()
      }
      return problemResponse(401, 'Authentication is required.')
    })

    renderApp('/seniority-levels')

    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
  })

  test('logs out', async () => {
    const { requests } = stubFetch((request) =>
      request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens()) : jsonResponse(204),
    )
    const { user } = renderApp('/')

    await user.click(await screen.findByRole('button', { name: 'Log out' }))

    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    expect(count(requests, '/api/v1/auth/logout')).toBe(1)
  })

  test('the next login after a logout starts on the home page', async () => {
    let loggedIn = true
    stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          return loggedIn ? jsonResponse(200, tokens()) : LOGIN_ENDED()
        case '/api/v1/auth/logout':
          loggedIn = false
          return jsonResponse(204)
        case '/api/v1/auth/login':
          return jsonResponse(200, tokens('token-2', { firstName: 'Grace' }))
        default:
          return jsonResponse(200, page([seniorityLevel()]))
      }
    })
    const { user } = renderApp('/seniority-levels')

    await screen.findByRole('rowheader', { name: 'Senior' })
    await user.click(screen.getByRole('button', { name: 'Log out' }))
    await user.type(await screen.findByLabelText('Email'), 'grace@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('heading', { name: 'Welcome, Grace' })).toBeInTheDocument()
  })

  test('a refresh that finishes after the logout does not log the user in again', async () => {
    let finishRefresh: (response: Response) => void = () => {}
    let refreshes = 0
    stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          refreshes += 1
          return refreshes === 1
            ? jsonResponse(200, tokens())
            : new Promise<Response>((resolve) => {
                finishRefresh = resolve
              })
        case '/api/v1/auth/logout':
          return jsonResponse(204)
        default:
          // The access token has expired: the list needs a refresh, which is still running at the logout
          return problemResponse(401, 'Authentication is required.')
      }
    })
    const { user } = renderApp('/seniority-levels')

    await waitFor(() => expect(refreshes).toBe(2))
    await user.click(screen.getByRole('button', { name: 'Log out' }))
    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    finishRefresh(jsonResponse(200, tokens('token-late')))

    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.getByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Log out' })).not.toBeInTheDocument()
  })

  test('logs out locally when the server cannot be reached', async () => {
    let reachable = true
    stubFetch(() => {
      if (!reachable) {
        networkFailure()
      }
      return jsonResponse(200, tokens())
    })
    const { user } = renderApp('/')

    const logOut = await screen.findByRole('button', { name: 'Log out' })
    reachable = false
    await user.click(logOut)

    await waitFor(() => expect(screen.getByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument())
  })
})
