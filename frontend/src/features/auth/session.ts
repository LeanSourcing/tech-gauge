import { setAccessToken } from '../../shared/api/accessToken'
import { refreshAccessToken, setRefreshHandler } from '../../shared/api/http'
import { ApiError } from '../../shared/api/problem'
import * as authApi from './api'
import { announce, type TabEvent } from './tabSync'
import type { CurrentUser, TokenResponse } from './types'

/**
 * Why a login ended while the tab was logged in: it expired or was revoked (`expired`), or another tab logged out
 * (`logged-out-elsewhere`) or found it ended (`expired-elsewhere`). Absent after a logout in this tab or a page load.
 * `expired` and `expired-elsewhere` show the same message; only after an end elsewhere does the next login start on
 * the home page instead of the page that was open.
 */
export type EndReason = 'expired' | 'expired-elsewhere' | 'logged-out-elsewhere'

export type AuthState =
  | { status: 'loading' }
  | { status: 'anonymous'; ended?: EndReason }
  /** The login could not be checked, for example because the server is down. */
  | { status: 'unavailable'; error: unknown }
  | { status: 'authenticated'; user: CurrentUser }

let state: AuthState = { status: 'loading' }
/** Changes when a login ends or starts, so that a refresh started before cannot restore or replace it. */
let generation = 0
/** Whether the last refresh finished after the login had ended or started, and its result was ignored. */
let lastRefreshIgnored = false
const listeners = new Set<() => void>()

function setState(next: AuthState): void {
  state = next
  listeners.forEach((listener) => listener())
}

export function getAuthState(): AuthState {
  return state
}

export function subscribeToAuth(listener: () => void): () => void {
  listeners.add(listener)
  return () => {
    listeners.delete(listener)
  }
}

export function startSession(tokens: TokenResponse): void {
  setAccessToken(tokens.accessToken)
  setState({ status: 'authenticated', user: tokens.user })
}

export function endSession(ended?: EndReason): void {
  generation += 1
  setAccessToken(null)
  setState(ended ? { status: 'anonymous', ended } : { status: 'anonymous' })
}

/**
 * Gets a new access token with the refresh token cookie; the user's roles may have changed since. A 401 means the
 * login has ended. Other failures (server down) are thrown and do not log the user out.
 */
async function refreshSession(): Promise<boolean> {
  const started = generation
  lastRefreshIgnored = false
  try {
    const tokens = await authApi.refresh()
    if (started !== generation) {
      lastRefreshIgnored = true
      return false
    }
    startSession(tokens)
    return true
  } catch (error) {
    if (started !== generation) {
      lastRefreshIgnored = true
      return false
    }
    if (error instanceof ApiError && error.status === 401) {
      // The cookie is shared, so the login has ended for every tab; they are told only if this tab was logged in.
      // A tab that is already logged out keeps its message.
      if (state.status === 'authenticated') {
        announce('login-ended')
        endSession('expired')
      } else if (state.status !== 'anonymous') {
        endSession()
      }
      return false
    }
    throw error
  }
}

setRefreshHandler(refreshSession)

/** Restores the login after a page load. */
export async function restoreSession(): Promise<void> {
  if (state.status !== 'loading') {
    setState({ status: 'loading' })
  }
  try {
    await refreshAccessToken()
  } catch (error) {
    setState({ status: 'unavailable', error })
  }
}

/** A new login replaces whatever a refresh still running would bring. */
function startNewSession(tokens: TokenResponse): void {
  generation += 1
  startSession(tokens)
  announce('logged-in')
}

export async function login(email: string, password: string): Promise<void> {
  startNewSession(await authApi.login({ email, password }))
}

/** Ends the login locally even if the server cannot be reached. */
export async function logout(): Promise<void> {
  generation += 1
  try {
    await authApi.logout()
  } catch {
    // The refresh token cookie stays until it expires; this tab no longer has an access token
  } finally {
    endSession()
    announce('logged-out')
  }
}

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  startNewSession(await authApi.changePassword({ currentPassword, newPassword }))
}

/**
 * Picks up a login made in another tab with the shared cookie. A refresh that was already running is joined; if it
 * started before a logout received from another tab, its result is ignored, so one more refresh is needed while this
 * tab is still logged out (not after a login here).
 */
async function pickUpLogin(): Promise<void> {
  try {
    if (!(await refreshAccessToken()) && lastRefreshIgnored && state.status !== 'authenticated') {
      await refreshAccessToken()
    }
  } catch {
    // The server cannot be reached; the tab keeps its state and tries again at its next request
  }
}

/**
 * An event from another tab (FRN-05 T3, T4). A logout or an ended login ends this tab's login at once, without
 * calling the server; refreshes still running are ignored. A login or password change elsewhere is picked up with one
 * refresh of the shared cookie, which may also bring another user.
 */
export function receiveTabEvent(event: TabEvent): void {
  if (event === 'logged-in') {
    void pickUpLogin()
  } else if (state.status === 'authenticated') {
    endSession(event === 'logged-out' ? 'logged-out-elsewhere' : 'expired-elsewhere')
  } else if (state.status !== 'anonymous') {
    // Still checking the login, or the server could not be reached: a refresh still running must not restore it,
    // but there was no login in this tab to mention
    endSession()
  }
}

/** Test support: the initial state, without notifying anyone. */
export function resetSessionForTests(): void {
  setAccessToken(null)
  state = { status: 'loading' }
  setRefreshHandler(refreshSession)
}
