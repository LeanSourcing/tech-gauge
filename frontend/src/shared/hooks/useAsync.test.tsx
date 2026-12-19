import { act, renderHook, waitFor } from '@testing-library/react'
import { describe, expect, test, vi } from 'vitest'
import { useAsync } from './useAsync'

describe('useAsync', () => {
  test('loads, keeps the data while loading again for a new key, and cancels the old request', async () => {
    const signals: AbortSignal[] = []
    const resolvers: ((value: string) => void)[] = []
    const load = (signal: AbortSignal) => {
      signals.push(signal)
      return new Promise<string>((resolve) => resolvers.push(resolve))
    }
    const { result, rerender } = renderHook(({ key }) => useAsync(load, key), { initialProps: { key: 'a' } })

    expect(result.current.status).toBe('loading')
    await act(async () => resolvers[0]('first'))
    expect(result.current).toMatchObject({ status: 'success', data: 'first' })

    rerender({ key: 'b' })
    expect(result.current).toMatchObject({ status: 'loading', data: 'first' })
    rerender({ key: 'c' })
    expect(signals[1].aborted).toBe(true)
    await act(async () => resolvers[1]('stale'))
    expect(result.current.status).toBe('loading')
    await act(async () => resolvers[2]('third'))
    expect(result.current).toMatchObject({ status: 'success', data: 'third' })
  })

  test('reports failures and loads again on reload', async () => {
    const load = vi.fn<(signal: AbortSignal) => Promise<string>>()
    load.mockRejectedValueOnce(new Error('down')).mockResolvedValueOnce('back')
    const { result } = renderHook(() => useAsync(load, 'key'))

    await waitFor(() => expect(result.current.status).toBe('error'))
    expect(result.current.error).toEqual(new Error('down'))
    act(() => result.current.reload())

    await waitFor(() => expect(result.current).toMatchObject({ status: 'success', data: 'back' }))
    expect(load).toHaveBeenCalledTimes(2)
  })
})
