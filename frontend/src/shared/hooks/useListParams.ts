import { useState, type FormEvent } from 'react'
import { useSearchParams } from 'react-router'

/** The allowed values of each filter in the address, as a list or a check; other values are ignored. */
export type FilterValues = Record<string, readonly string[] | ((value: string) => boolean)>

/**
 * The search, the filters and the page of a list, kept in the address so that they survive a reload and can be
 * shared. The search box follows the address, for example after the browser's back button.
 */
export function useListParams<F extends FilterValues>(allowed: F) {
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
  const [searchInput, setSearchInput] = useState(search)
  const [shownSearch, setShownSearch] = useState(search)
  if (search !== shownSearch) {
    setShownSearch(search)
    setSearchInput(search)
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

  function submitSearch(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    update({ search: searchInput.trim() || null, page: null })
  }

  function goToPage(next: number) {
    update({ page: next > 0 ? String(next) : null })
  }

  const filtered = search !== '' || Object.values(filters).some((value) => value !== null)
  return { search, page, filters, filtered, searchInput, setSearchInput, filter, submitSearch, goToPage }
}
