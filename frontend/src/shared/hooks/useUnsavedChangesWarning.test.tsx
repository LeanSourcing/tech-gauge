import { renderHook } from '@testing-library/react'
import { describe, expect, test } from 'vitest'
import { useUnsavedChangesWarning } from './useUnsavedChangesWarning'

function leavePage(): boolean {
  const event = new Event('beforeunload', { cancelable: true })
  window.dispatchEvent(event)
  return event.defaultPrevented
}

describe('useUnsavedChangesWarning', () => {
  test('asks before leaving only while active, and stops when unmounted', () => {
    const { rerender, unmount } = renderHook(({ active }) => useUnsavedChangesWarning(active), { initialProps: { active: false } })
    expect(leavePage()).toBe(false)

    rerender({ active: true })
    expect(leavePage()).toBe(true)

    rerender({ active: false })
    expect(leavePage()).toBe(false)

    rerender({ active: true })
    unmount()
    expect(leavePage()).toBe(false)
  })
})
