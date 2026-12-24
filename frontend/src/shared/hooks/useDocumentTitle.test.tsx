import { renderHook } from '@testing-library/react'
import { afterEach, describe, expect, test } from 'vitest'
import { useDocumentTitle } from './useDocumentTitle'

describe('useDocumentTitle', () => {
  afterEach(() => {
    document.title = 'TechGauge'
  })

  test('sets the title while shown and puts the previous one back', () => {
    document.title = 'TechGauge'
    const { rerender, unmount } = renderHook(({ title }: { title: string | null }) => useDocumentTitle(title), { initialProps: { title: 'First' } })
    expect(document.title).toBe('First')

    rerender({ title: 'Second' })
    expect(document.title).toBe('Second')
    unmount()
    expect(document.title).toBe('TechGauge')
  })

  test('changes nothing while there is no title yet', () => {
    document.title = 'TechGauge'
    renderHook(() => useDocumentTitle(null))

    expect(document.title).toBe('TechGauge')
  })
})
