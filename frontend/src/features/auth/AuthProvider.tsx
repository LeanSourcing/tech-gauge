import { useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react'
import { changePassword, getAuthState, login, logout, restoreSession, subscribeToAuth } from './session'
import { AuthContext, type AuthContextValue } from './useAuth'

/** Provides the login state and restores the login when the page loads. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const state = useSyncExternalStore(subscribeToAuth, getAuthState)

  useEffect(() => {
    if (getAuthState().status === 'loading') {
      void restoreSession()
    }
  }, [])

  const value = useMemo<AuthContextValue>(
    () => ({ state, login, logout, changePassword, retry: () => void restoreSession() }),
    [state],
  )
  return <AuthContext value={value}>{children}</AuthContext>
}
