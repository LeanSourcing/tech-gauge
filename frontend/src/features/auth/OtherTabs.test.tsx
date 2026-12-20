import { screen, waitFor, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, test } from 'vitest'
import { openChannels } from '../../test/fakeBroadcastChannel'
import { jsonResponse, networkFailure, problemResponse, stubFetch, type RecordedRequest } from '../../test/fetchStub'
import { page, seniorityLevel, tokens } from '../../test/fixtures'
import { renderApp } from '../../test/renderApp'

const LOGIN_ENDED = () => problemResponse(401, 'Your login has ended. Log in again.')
const GRACE = { id: '00000000-0000-0000-0000-000000000002', firstName: 'Grace', lastName: 'Hopper' }

/** Another tab of the same browser: what it sends reaches the application, and it records what the application sends. */
let otherTab: BroadcastChannel
let received: unknown[]

beforeEach(() => {
  received = []
  otherTab = new BroadcastChannel('techgauge-auth')
  otherTab.onmessage = (event) => received.push(event.data)
})

afterEach(() => {
  otherTab.close()
})

function count(requests: RecordedRequest[], path: string): number {
  return requests.filter((request) => request.path === path).length
}

/** Logs in with the form and waits for the home page. */
async function logIn(user: ReturnType<typeof renderApp>['user'], firstName = 'Ada') {
  await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
  await user.type(screen.getByLabelText('Password'), 'correct horse battery')
  await user.click(screen.getByRole('button', { name: 'Log in' }))
  return screen.findByRole('heading', { name: `Welcome, ${firstName}` })
}

describe('a logout or an ended login in another tab', () => {
  test('ends the login here at once, without calling the server, and the next login starts on the home page', async () => {
    const { requests } = stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          return count(requests, '/api/v1/auth/refresh') === 1 ? jsonResponse(200, tokens()) : LOGIN_ENDED()
        case '/api/v1/auth/login':
          return jsonResponse(200, tokens('token-2'))
        default:
          return jsonResponse(200, page([seniorityLevel()]))
      }
    })
    const { user } = renderApp('/seniority-levels')
    await screen.findByRole('rowheader', { name: 'Senior' })
    const before = requests.length

    otherTab.postMessage('logged-out')

    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('You have been logged out in another tab.'))
    expect(requests.slice(before)).toEqual([])
    expect(await logIn(user)).toBeInTheDocument()
    expect(screen.queryByRole('rowheader', { name: 'Senior' })).not.toBeInTheDocument()
  })

  test('says when the login has ended', async () => {
    stubFetch(() => jsonResponse(200, tokens()))
    renderApp('/')
    await screen.findByRole('button', { name: 'Log out' })

    otherTab.postMessage('login-ended')

    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Your login has ended. Log in again.'))
  })

  test('a refresh that finishes after the message does not log the user in again', async () => {
    let finishRefresh: (response: Response) => void = () => {}
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        return refreshes === 1
          ? jsonResponse(200, tokens())
          : new Promise<Response>((resolve) => {
              finishRefresh = resolve
            })
      }
      return problemResponse(401, 'Authentication is required.')
    })
    renderApp('/seniority-levels')

    await waitFor(() => expect(refreshes).toBe(2))
    otherTab.postMessage('logged-out')
    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    finishRefresh(jsonResponse(200, tokens('token-late')))

    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.getByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
  })
})

describe('the channel', () => {
  test('is open while the application is shown, and closed afterwards', async () => {
    stubFetch(() => LOGIN_ENDED())
    const { unmount } = renderApp('/')
    await screen.findByRole('heading', { name: 'Log in to TechGauge' })
    expect(openChannels('techgauge-auth')).toBe(2)

    unmount()

    expect(openChannels('techgauge-auth')).toBe(1)
  })
})

describe('a message while the login is being checked', () => {
  test('ends the check without mentioning another tab', async () => {
    let finishRefresh: (response: Response) => void = () => {}
    stubFetch(
      () =>
        new Promise<Response>((resolve) => {
          finishRefresh = resolve
        }),
    )
    renderApp('/')
    await screen.findByText('Checking your login…')

    otherTab.postMessage('logged-out')
    expect(await screen.findByRole('heading', { name: 'Log in to TechGauge' })).toBeInTheDocument()
    finishRefresh(jsonResponse(200, tokens()))

    await new Promise((resolve) => setTimeout(resolve, 100))
    expect(screen.getByRole('status')).toBeEmptyDOMElement()
    expect(screen.queryByRole('button', { name: 'Log out' })).not.toBeInTheDocument()
  })
})

describe('a login in another tab', () => {
  test('logs in a tab that shows the login page', async () => {
    let loggedIn = false
    stubFetch((request) => (request.path === '/api/v1/auth/refresh' && !loggedIn ? LOGIN_ENDED() : jsonResponse(200, tokens())))
    renderApp('/')
    await screen.findByRole('heading', { name: 'Log in to TechGauge' })
    expect(screen.getByRole('status')).toBeEmptyDOMElement()

    loggedIn = true
    otherTab.postMessage('logged-in')

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
  })

  test('ends the password-change-only state after the password was changed in another tab', async () => {
    let changed = false
    stubFetch(() => jsonResponse(200, tokens('token-1', { mustChangePassword: !changed, roles: ['HR'] })))
    renderApp('/')
    expect(await screen.findByRole('heading', { name: 'Change password' })).toBeInTheDocument()
    expect(screen.queryByRole('navigation', { name: 'Main' })).not.toBeInTheDocument()

    changed = true
    otherTab.postMessage('logged-in')

    expect(await screen.findByRole('navigation', { name: 'Main' })).toBeInTheDocument()
  })

  test('as another user, mounts the pages again and goes to the home page', async () => {
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        return jsonResponse(200, refreshes === 1 ? tokens() : tokens('token-2', GRACE))
      }
      return jsonResponse(200, page([seniorityLevel()]))
    })
    renderApp('/seniority-levels')
    await screen.findByRole('rowheader', { name: 'Senior' })

    otherTab.postMessage('logged-in')

    expect(await screen.findByRole('heading', { name: 'Welcome, Grace' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('You are now logged in as Grace Hopper in this tab too.'))
    expect(within(screen.getByRole('banner')).getByText('Grace Hopper')).toBeInTheDocument()
  })

  test('as another user, also shows the notice when the home page is already open', async () => {
    let refreshes = 0
    stubFetch(() => {
      refreshes += 1
      return jsonResponse(200, refreshes === 1 ? tokens() : tokens('token-2', GRACE))
    })
    renderApp('/')
    await screen.findByRole('heading', { name: 'Welcome, Ada' })

    otherTab.postMessage('logged-in')

    expect(await screen.findByRole('heading', { name: 'Welcome, Grace' })).toBeInTheDocument()
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('You are now logged in as Grace Hopper in this tab too.'))
  })

  test('as another user who must change the password, goes to the password change with the notice', async () => {
    let refreshes = 0
    stubFetch(() => {
      refreshes += 1
      return jsonResponse(200, refreshes === 1 ? tokens() : tokens('token-2', { ...GRACE, mustChangePassword: true }))
    })
    renderApp('/')
    await screen.findByRole('heading', { name: 'Welcome, Ada' })

    otherTab.postMessage('logged-in')

    expect(await screen.findByRole('heading', { name: 'Change password' })).toBeInTheDocument()
    await waitFor(() =>
      expect(screen.getByText('You are now logged in as Grace Hopper in this tab too.')).toHaveAttribute('role', 'status'),
    )
  })

  test('is picked up even when a refresh started before a logout was still running', async () => {
    let finishRefresh: (response: Response) => void = () => {}
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        if (refreshes === 2) {
          return new Promise<Response>((resolve) => {
            finishRefresh = resolve
          })
        }
        return jsonResponse(200, tokens(`token-${refreshes}`))
      }
      // The access token has expired: the list needs a refresh, which is still running at the messages
      return request.headers.get('Authorization') === 'Bearer token-1'
        ? problemResponse(401, 'Authentication is required.')
        : jsonResponse(200, page([seniorityLevel()]))
    })
    renderApp('/seniority-levels')
    await waitFor(() => expect(refreshes).toBe(2))

    otherTab.postMessage('logged-out')
    await screen.findByRole('heading', { name: 'Log in to TechGauge' })
    otherTab.postMessage('logged-in')
    await new Promise((resolve) => setTimeout(resolve, 20))
    finishRefresh(jsonResponse(200, tokens('token-late')))

    expect(await screen.findByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
    expect(refreshes).toBe(3)
  })

  test('a login here is not replaced by a refresh that was still running', async () => {
    let finishRefresh: (response: Response) => void = () => {}
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/login') {
        return jsonResponse(200, tokens('token-mine'))
      }
      refreshes += 1
      return refreshes === 1
        ? LOGIN_ENDED()
        : new Promise<Response>((resolve) => {
            finishRefresh = resolve
          })
    })
    const { user } = renderApp('/')
    await screen.findByRole('heading', { name: 'Log in to TechGauge' })

    otherTab.postMessage('logged-in')
    await waitFor(() => expect(refreshes).toBe(2))
    expect(await logIn(user)).toBeInTheDocument()
    finishRefresh(jsonResponse(200, tokens('token-other', GRACE)))

    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.getByRole('heading', { name: 'Welcome, Ada' })).toBeInTheDocument()
  })

  test('keeps the page when the same user logged in again', async () => {
    stubFetch((request) => (request.path === '/api/v1/auth/refresh' ? jsonResponse(200, tokens()) : jsonResponse(200, page([seniorityLevel()]))))
    renderApp('/seniority-levels')
    await screen.findByRole('rowheader', { name: 'Senior' })

    otherTab.postMessage('logged-in')

    await new Promise((resolve) => setTimeout(resolve, 50))
    expect(screen.getByRole('heading', { name: 'Seniority levels' })).toBeInTheDocument()
    expect(screen.getByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
  })
})

describe('telling the other tabs', () => {
  test('a login and a logout here', async () => {
    let loggedIn = false
    stubFetch((request) => {
      switch (request.path) {
        case '/api/v1/auth/refresh':
          return loggedIn ? jsonResponse(200, tokens()) : LOGIN_ENDED()
        case '/api/v1/auth/login':
          loggedIn = true
          return jsonResponse(200, tokens())
        case '/api/v1/auth/logout':
          loggedIn = false
          return jsonResponse(204)
        default:
          return jsonResponse(200, page([]))
      }
    })
    const { user } = renderApp('/')

    await logIn(user)
    await user.click(screen.getByRole('button', { name: 'Log out' }))
    await screen.findByRole('heading', { name: 'Log in to TechGauge' })

    await waitFor(() => expect(received).toEqual(['logged-in', 'logged-out']))
  })

  test('a logout here when the server cannot be reached', async () => {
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

    await waitFor(() => expect(received).toEqual(['logged-out']))
  })

  test('a password change here', async () => {
    stubFetch((request) =>
      jsonResponse(200, tokens('token-1', { mustChangePassword: request.path === '/api/v1/auth/refresh' })),
    )
    const { user } = renderApp('/')

    await user.type(await screen.findByLabelText('Current password'), 'temporary-password')
    await user.type(screen.getByLabelText('New password'), 'a much longer password')
    await user.type(screen.getByLabelText('Repeat the new password'), 'a much longer password')
    await user.click(screen.getByRole('button', { name: 'Change password' }))

    await waitFor(() => expect(received).toEqual(['logged-in']))
  })

  test('a login that ended while this tab was logged in, but not a page load without a login', async () => {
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
    await waitFor(() => expect(screen.getByRole('status')).toHaveTextContent('Your login has ended. Log in again.'))
    await waitFor(() => expect(received).toEqual(['login-ended']))
  })

  test('after its own ended login, the next login returns to the page that was open', async () => {
    let refreshes = 0
    stubFetch((request) => {
      if (request.path === '/api/v1/auth/refresh') {
        refreshes += 1
        return refreshes === 1 ? jsonResponse(200, tokens()) : LOGIN_ENDED()
      }
      if (request.path === '/api/v1/auth/login') {
        return jsonResponse(200, tokens('token-new'))
      }
      return request.headers.get('Authorization') === 'Bearer token-new'
        ? jsonResponse(200, page([seniorityLevel()]))
        : problemResponse(401, 'Authentication is required.')
    })
    const { user } = renderApp('/seniority-levels')

    await user.type(await screen.findByLabelText('Email'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'correct horse battery')
    await user.click(screen.getByRole('button', { name: 'Log in' }))

    expect(await screen.findByRole('rowheader', { name: 'Senior' })).toBeInTheDocument()
  })

  test('nothing when the page loads without a login', async () => {
    stubFetch(() => LOGIN_ENDED())
    renderApp('/')

    await screen.findByRole('heading', { name: 'Log in to TechGauge' })
    await new Promise((resolve) => setTimeout(resolve, 20))
    expect(received).toEqual([])
  })
})
