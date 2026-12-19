import { Outlet } from 'react-router'
import type { ApplicationRole } from '../features/auth/types'
import { useAuth } from '../features/auth/useAuth'
import { ForbiddenPage } from './pages/ForbiddenPage'

/** Shows the page only to users with one of the roles. Only shapes the UI: the backend enforces access. */
export function RequireRole({ roles }: { roles: readonly ApplicationRole[] }) {
  const { state } = useAuth()
  if (state.status !== 'authenticated') {
    return null
  }
  return state.user.roles.some((role) => roles.includes(role)) ? <Outlet /> : <ForbiddenPage />
}
