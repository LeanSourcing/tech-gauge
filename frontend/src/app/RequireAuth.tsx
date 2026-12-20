import { useMemo, useState } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { ErrorState } from '../shared/components/ErrorState'
import { LoadingState } from '../shared/components/LoadingState'
import { useAuth } from '../features/auth/useAuth'

export const CHANGE_PASSWORD_PATH = '/change-password'

/**
 * Shows the page only to logged-in users. Others go to the login page, which returns them here afterwards, unless the
 * login was ended in another tab: the next user may be someone else, so they start on the home page. A user with a
 * temporary password can only change it.
 *
 * When the user changes without a logout in this tab (another user logged in in another tab), only a redirect to the
 * home page is rendered: every page is unmounted, nothing loaded for the previous user stays on screen, and the home
 * page starts again with a notice (FRN-05 T5).
 */
export function RequireAuth() {
  const { state, retry } = useAuth()
  const location = useLocation()
  const userId = state.status === 'authenticated' ? state.user.id : null
  const [shownUserId, setShownUserId] = useState(userId)
  /** The history entry that was shown when the user changed; the redirect applies until the address has moved on. */
  const [switchedAt, setSwitchedAt] = useState<string | null>(null)
  if (userId !== shownUserId) {
    setShownUserId(userId)
    setSwitchedAt(userId !== null && shownUserId !== null ? location.key : null)
  }
  // React Router applies navigations as transitions: the user's change is rendered first, at the old address. The
  // redirect is therefore tied to that history entry, and the pages are shown again only once the address has moved
  // on; otherwise they would mount at the old address before the redirect, without its notice.
  if (switchedAt !== null && userId === shownUserId && switchedAt !== location.key) {
    setSwitchedAt(null)
  }
  const switching = switchedAt !== null && switchedAt === location.key
  // One object per user: `Navigate` navigates again whenever its state object changes
  const user = state.status === 'authenticated' ? state.user : null
  const switchRedirect = useMemo(
    () =>
      user && {
        to: user.mustChangePassword ? CHANGE_PASSWORD_PATH : '/',
        state: { notice: `You are now logged in as ${user.firstName} ${user.lastName} in this tab too.` },
      },
    [user],
  )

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
      return state.ended === 'logged-out-elsewhere' || state.ended === 'expired-elsewhere' ? (
        <Navigate to="/login" replace />
      ) : (
        <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
      )
    case 'authenticated':
      if (switching && switchRedirect) {
        return <Navigate to={switchRedirect.to} replace state={switchRedirect.state} />
      }
      if (state.user.mustChangePassword && location.pathname !== CHANGE_PASSWORD_PATH) {
        return <Navigate to={CHANGE_PASSWORD_PATH} replace />
      }
      return <Outlet />
  }
}
