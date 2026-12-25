import { act, renderHook } from '@testing-library/react'
import type { FormEvent, ReactNode } from 'react'
import { MemoryRouter, useSearchParams } from 'react-router'
import { describe, expect, test } from 'vitest'
import { useListParams } from './useListParams'

const FILTERS = { status: ['ACTIVE', 'DRAFT'], tag: (value: string) => value.length <= 5 } as const
const submit = { preventDefault: () => undefined } as FormEvent<HTMLFormElement>

function render(path: string) {
  const wrapper = ({ children }: { children: ReactNode }) => <MemoryRouter initialEntries={[path]}>{children}</MemoryRouter>
  return renderHook(
    () => {
      const [params] = useSearchParams()
      return { list: useListParams(FILTERS, ['tag']), address: params.toString() }
    },
    { wrapper },
  )
}

describe('useListParams text filters', () => {
  test('starts from the address and ignores values that are not allowed', () => {
    const { result } = render('/?search=gc&tag=toolong&status=OTHER')

    expect(result.current.list.searchInput).toBe('gc')
    expect(result.current.list.textInput('tag')).toBe('')
    expect(result.current.list.filters).toEqual({ status: null, tag: null })
    expect(result.current.list.filtered).toBe(true)
  })

  test('applies the typed text filters together with the search, trimmed, on the first page', () => {
    const { result } = render('/?page=3&status=ACTIVE')

    act(() => {
      result.current.list.setSearchInput(' garbage ')
      result.current.list.setTextInput('tag', ' jvm ')
    })
    expect(result.current.address).toBe('page=3&status=ACTIVE')
    act(() => result.current.list.submitSearch(submit))

    expect(result.current.address).toBe('status=ACTIVE&search=garbage&tag=jvm')
    expect(result.current.list.filters).toEqual({ status: 'ACTIVE', tag: 'jvm' })
  })

  test('keeps unsubmitted typing when a select filter changes, and clears an emptied text filter', () => {
    const { result } = render('/?tag=gc')

    act(() => result.current.list.setTextInput('tag', 'jv'))
    act(() => result.current.list.filter('status', 'DRAFT'))
    expect(result.current.list.textInput('tag')).toBe('jv')

    act(() => result.current.list.setTextInput('tag', '  '))
    act(() => result.current.list.submitSearch(submit))
    expect(result.current.address).toBe('status=DRAFT')
    expect(result.current.list.textInput('tag')).toBe('')
  })
})

describe('useListParams setFilters', () => {
  test('sets and removes several filters at once, on the first page', () => {
    const { result } = render('/?page=2&status=ACTIVE&search=gc')

    act(() => result.current.list.setFilters({ status: 'DRAFT', tag: 'jvm' }))
    expect(result.current.address).toBe('status=DRAFT&search=gc&tag=jvm')

    act(() => result.current.list.setFilters({ status: '', tag: '' }))
    expect(result.current.address).toBe('search=gc')
  })
})
