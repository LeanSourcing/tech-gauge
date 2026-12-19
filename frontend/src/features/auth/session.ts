import { setAccessToken } from '../../shared/api/accessToken'
import { refreshAccessToken, setRefreshHandler } from '../../shared/api/http'
import { ApiError } from '../../shared/api/problem'
import * as authApi from './api'
import type { CurrentUser, TokenResponse } from './types'

export type AuthState =
  | { status: 'loading' }
  | { status: 'anonymous' }
  /** The login could not be checked, for example because the server is down. */
  | { status: 'unavailable'; error: unknown }
  | { status: 'authenticated'; user: CurrentUser }

let state: AuthState = { status: 'loading' }
/** Changes when a login ends, so that a refresh started before cannot restore it. */
let generation = 0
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

export function endSession(): void {
  generation += 1
  setAccessToken(null)
  setState({ status: 'anonymous' })
}

/**
 * Gets a new access token with the refresh token cookie; the user's roles may have changed since. A 401 means the
 * login has ended. Other failures (server down) are thrown and do not log the user out.
 */
async function refreshSession(): Promise<boolean> {
  const started = generation
  try {
    const tokens = await authApi.refresh()
    if (started !== generation) {
      return false
    }
    startSession(tokens)
    return true
  } catch (error) {
    if (started !== generation) {
      return false
    }
    if (error instanceof ApiError && error.status === 401) {
      endSession()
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

export async function login(email: string, password: string): Promise<void> {
  startSession(await authApi.login({ email, password }))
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
  }
}

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  startSession(await authApi.changePassword({ currentPassword, newPassword }))
}

/** Test support: the initial state, without notifying anyone. */
export function resetSessionForTests(): void {
  setAccessToken(null)
  state = { status: 'loading' }
  setRefreshHandler(refreshSession)
}
