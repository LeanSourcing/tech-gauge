import { Navigate, Outlet, useLocation } from 'react-router'
import { ErrorState } from '../shared/components/ErrorState'
import { LoadingState } from '../shared/components/LoadingState'
import { useAuth } from '../features/auth/useAuth'

export const CHANGE_PASSWORD_PATH = '/change-password'

/**
 * Shows the page only to logged-in users. Others go to the login page, which returns them here afterwards. A user
 * with a temporary password can only change it.
 */
export function RequireAuth() {
  const { state, retry } = useAuth()
  const location = useLocation()

  switch (state.status) {
    case 'loading':
      return (
        <main className="centered">
          <LoadingState label="Checking your login" />
        </main>
      )
    case 'unavailable':
      return (
        <main className="centered">
          <ErrorState error={state.error} onRetry={retry} />
        </main>
      )
    case 'anonymous':
      return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
    case 'authenticated':
      if (state.user.mustChangePassword && location.pathname !== CHANGE_PASSWORD_PATH) {
        return <Navigate to={CHANGE_PASSWORD_PATH} replace />
      }
      return <Outlet />
  }
}
