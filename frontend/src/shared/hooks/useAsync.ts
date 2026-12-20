import { useEffect, useEffectEvent, useState } from 'react'

export type AsyncState<T> =
  | { status: 'loading'; data?: T; error?: undefined }
  | { status: 'success'; data: T; error?: undefined }
  | { status: 'error'; data?: T; error: unknown }

export type AsyncResult<T> = AsyncState<T> & { reload: () => void }

interface Settled<T> {
  request: string
  data?: T
  error?: unknown
  failed: boolean
}

/**
 * Loads data and loads it again when the key changes, cancelling the previous request. The key names the request,
 * for example its query parameters. While a new request runs, the previous data stays available so that lists do not
 * flicker.
 */
export function useAsync<T>(load: (signal: AbortSignal) => Promise<T>, key: string | number): AsyncResult<T> {
  const [attempt, setAttempt] = useState(0)
  const [settled, setSettled] = useState<Settled<T> | null>(null)
  const request = `${attempt}:${key}`
  const loadData = useEffectEvent(load)

  useEffect(() => {
    const controller = new AbortController()
    loadData(controller.signal).then(
      (data) => {
        if (!controller.signal.aborted) {
          setSettled({ request, data, failed: false })
        }
      },
      (error: unknown) => {
        if (!controller.signal.aborted) {
          setSettled((previous) => ({ request, data: previous?.data, error, failed: true }))
        }
      },
    )
    return () => controller.abort()
  }, [request])

  const reload = () => setAttempt((value) => value + 1)
  if (settled?.request !== request) {
    return { status: 'loading', data: settled?.data, reload }
  }
  if (settled.failed) {
    return { status: 'error', data: settled.data, error: settled.error, reload }
  }
  return { status: 'success', data: settled.data as T, reload }
}
