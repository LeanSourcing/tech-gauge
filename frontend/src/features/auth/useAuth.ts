import { createContext, useContext } from 'react'
import type { AuthState } from './session'
import type { ApplicationRole } from './types'

export interface AuthContextValue {
  state: AuthState
  login: (email: string, password: string) => Promise<void>
  logout: () => Promise<void>
  changePassword: (currentPassword: string, newPassword: string) => Promise<void>
  /** Checks the login again after the server could not be reached. */
  retry: () => void
}

export const AuthContext = createContext<AuthContextValue | null>(null)

export function useAuth(): AuthContextValue {
  const value = useContext(AuthContext)
  if (!value) {
    throw new Error('useAuth must be used inside AuthProvider')
  }
  return value
}

/** Whether the logged-in user has the role. Only shapes the UI: the backend enforces access. */
export function useHasRole(role: ApplicationRole): boolean {
  const { state } = useAuth()
  return state.status === 'authenticated' && state.user.roles.includes(role)
}
