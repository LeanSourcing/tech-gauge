import { useEffect } from 'react'

/**
 * While `active`, the browser asks before the page is reloaded or closed. Navigation inside the application is not
 * covered: the forms ask before Cancel, and links are not blocked (FRN-04 Q3).
 */
export function useUnsavedChangesWarning(active: boolean) {
  useEffect(() => {
    if (!active) {
      return
    }
    function warn(event: BeforeUnloadEvent) {
      event.preventDefault()
    }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [active])
}
