import { useState } from 'react'
import type { AsyncResult } from './useAsync'
import { useNavigationNotice } from './useNavigationNotice'

interface Versioned {
  id: number
  version: number
}

/**
 * Changing the status of an item on its details page: activating or deactivating it (`S` is `boolean`), or moving it
 * to another status, such as archiving a question. After a change, the item returned by the backend is shown until
 * the next load, so the page never shows the old status with the new version pending. Only an item with the ID in the
 * address counts: after moving to another item on the same page, the previous one is not shown while the new one loads,
 * and a status change is never sent with the previous item's version.
 */
export function useStatusChange<T extends Versioned, S>(
  id: number,
  loaded: AsyncResult<T>,
  change: (target: S, version: number) => Promise<T>,
  message: (target: S) => string,
) {
  const [changed, setChanged] = useState<T | null>(null)
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>(null)
  const [notice, setNotice] = useNavigationNotice()
  const data = changed?.id === id ? changed : loaded.data?.id === id ? loaded.data : undefined

  async function changeStatus(target: S) {
    if (!data) {
      return
    }
    setBusy(true)
    setError(null)
    setNotice(null)
    try {
      setChanged(await change(target, data.version))
      setNotice(message(target))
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
