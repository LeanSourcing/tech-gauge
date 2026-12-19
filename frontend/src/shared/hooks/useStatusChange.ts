import { useState } from 'react'
import type { AsyncResult } from './useAsync'
import { useNavigationNotice } from './useNavigationNotice'

interface Versioned {
  id: string
  version: number
  active: boolean
}

interface StatusMessages {
  activated: string
  deactivated: string
}

/**
 * Activating and deactivating an item on its details page. After a change, the item returned by the backend is shown
 * until the next load, so the page never shows the old status with the new version pending.
 */
export function useStatusChange<T extends Versioned>(
  id: string,
  loaded: AsyncResult<T>,
  change: (active: boolean, version: number) => Promise<T>,
  messages: StatusMessages,
) {
  const [changed, setChanged] = useState<T | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [notice, setNotice] = useNavigationNotice()
  const data = changed?.id === id ? changed : loaded.data

  async function changeStatus(active: boolean) {
    if (!data) {
      return
    }
    setBusy(true)
    setError(null)
    setNotice(null)
    try {
      setChanged(await change(active, data.version))
      setNotice(active ? messages.activated : messages.deactivated)
    } catch (failure) {
      setError(failure)
    } finally {
      setBusy(false)
      setConfirming(false)
    }
  }

  /** Loads the item again, for example after someone else changed it. */
  function reload() {
    setError(null)
    setNotice(null)
    setChanged(null)
    loaded.reload()
  }

  return {
    data,
    loading: loaded.status === 'loading',
    loadError: loaded.status === 'error' ? loaded.error : null,
    busy,
    confirming,
    setConfirming,
    error,
    notice,
    changeStatus,
    reload,
  }
}
