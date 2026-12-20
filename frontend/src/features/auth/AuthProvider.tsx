import { useEffect, useMemo, useSyncExternalStore, type ReactNode } from 'react'
import { changePassword, getAuthState, login, logout, receiveTabEvent, restoreSession, subscribeToAuth } from './session'
import { connectTabs } from './tabSync'
import { AuthContext, type AuthContextValue } from './useAuth'

/** Provides the login state, restores the login when the page loads and keeps it in step with the other tabs. */
export function AuthProvider({ children }: { children: ReactNode }) {
  const state = useSyncExternalStore(subscribeToAuth, getAuthState)

  useEffect(() => {
    if (getAuthState().status === 'loading') {
      void restoreSession()
    }
  }, [])

  useEffect(() => connectTabs(receiveTabEvent), [])

  const value = useMemo<AuthContextValue>(
    () => ({ state, login, logout, changePassword, retry: () => void restoreSession() }),
    [state],
  )
  return <AuthContext value={value}>{children}</AuthContext>
}
