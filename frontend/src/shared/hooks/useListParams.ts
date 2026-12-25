import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'

/** The allowed values of each filter in the address, as a list or a check; other values are ignored. */
export type FilterValues = Record<string, readonly string[] | ((value: string) => boolean)>

/**
 * The search, the filters and the page of a list, kept in the address so that they survive a reload and can be
 * shared. `textFilters` are filters typed in a text box and applied together with the search. The text boxes follow
 * the address, for example after the browser's back button.
 */
export function useListParams<F extends FilterValues>(allowed: F, textFilters: readonly (keyof F & string)[] = []) {
  const [params, setParams] = useSearchParams()
  const search = params.get('search') ?? ''
  const page = Math.max(0, Number.parseInt(params.get('page') ?? '0', 10) || 0)
  const filters = Object.fromEntries(
    Object.entries(allowed).map(([name, values]) => {
      const value = params.get(name)
      const allowedValue = typeof values === 'function' ? values : (candidate: string) => values.includes(candidate)
      return [name, value !== null && allowedValue(value) ? value : null]
    }),
  ) as Record<keyof F, string | null>
  const addressText: Record<string, string> = { search }
  for (const name of textFilters) {
    addressText[name] = filters[name] ?? ''
  }
  const addressKey = JSON.stringify(addressText)
  const [inputs, setInputs] = useState(addressText)
  const [shownKey, setShownKey] = useState(addressKey)
  if (addressKey !== shownKey) {
    setShownKey(addressKey)
    setInputs(addressText)
  }

  /** Sets or, with null, removes address parameters. */
  function update(changes: Record<string, string | null>) {
    const next = new URLSearchParams(params)
    for (const [name, value] of Object.entries(changes)) {
      if (value) {
        next.set(name, value)
      } else {
        next.delete(name)
      }
    }
    setParams(next)
  }

  /** Changes a filter and returns to the first page. */
  function filter(name: keyof F & string, value: string) {
    update({ [name]: value || null, page: null })
  }

  /** Changes several filters together, empty values removing them, and returns to the first page. */
  function setFilters(changes: Partial<Record<keyof F & string, string>>) {
    update({ ...Object.fromEntries(Object.entries(changes).map(([name, value]) => [name, value || null])), page: null })
  }

  /** The text typed in the box of the search (`search`) or of a text filter. */
  function textInput(name: 'search' | (keyof F & string)): string {
    return inputs[name] ?? ''
  }

  function setTextInput(name: 'search' | (keyof F & string), value: string) {
    setInputs((current) => ({ ...current, [name]: value }))
  }

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    update({ ...Object.fromEntries(Object.entries(inputs).map(([name, value]) => [name, value.trim() || null])), page: null })
  }

  function goToPage(next: number) {
    update({ page: next > 0 ? String(next) : null })
  }

  const filtered = search !== '' || Object.values(filters).some((value) => value !== null)
  return {
    search,
    page,
    filters,
    filtered,
    searchInput: textInput('search'),
    setSearchInput: (value: string) => setTextInput('search', value),
    textInput,
    setTextInput,
    filter,
    setFilters,
    submitSearch,
    goToPage,
  }
}
