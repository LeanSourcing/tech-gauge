import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router'

/** The `notice` that the previous page passed in the navigation state, such as "saved". */
function noticeFrom(state: unknown): string | null {
  return typeof state === 'object' && state !== null && 'notice' in state && typeof state.notice === 'string'
    ? state.notice
    : null
}

/**
 * A message for the user, starting with the one passed by the page that navigated here. That one is removed from the
 * history entry once read, so that a browser reload or going back does not show it again.
 */
export function useNavigationNotice() {
  const location = useLocation()
  const navigate = useNavigate()
  const [notice, setNotice] = useState<string | null>(() => noticeFrom(location.state))

  useEffect(() => {
    if (noticeFrom(location.state)) {
      navigate(location.pathname, { replace: true, state: null })
    }
  }, [location.state, location.pathname, navigate])

  return [notice, setNotice] as const
}
