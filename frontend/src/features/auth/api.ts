import { request } from '../../shared/api/http'
import type { ChangePasswordRequest, LoginRequest, TokenResponse } from './types'

export function login(body: LoginRequest): Promise<TokenResponse> {
  return request('/auth/login', { method: 'POST', body, authenticated: false })
}

/** Uses the refresh token cookie and replaces it. */
export function refresh(): Promise<TokenResponse> {
  return request('/auth/refresh', { method: 'POST', authenticated: false })
}

export function logout(): Promise<void> {
  return request('/auth/logout', { method: 'POST', authenticated: false })
}

/** Ends the user's other logins and returns new tokens for this one. */
export function changePassword(body: ChangePasswordRequest): Promise<TokenResponse> {
  return request('/me/password', { method: 'PUT', body })
}
