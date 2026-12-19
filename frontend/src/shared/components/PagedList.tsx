import type { ReactNode } from 'react'
import type { PageResponse } from '../api/pagination'
import type { AsyncResult } from '../hooks/useAsync'
import { EmptyState } from './EmptyState'
import { ErrorState } from './ErrorState'
import { LoadingState } from './LoadingState'
import { Pagination } from './Pagination'

interface PagedListProps<T> {
  result: AsyncResult<PageResponse<T>>
  /** For the loading message, for example "seniority levels". */
  label: string
  /** Whether a search or filter is applied, which changes the empty message. */
  filtered: boolean
  emptyMessage: string
  noMatchMessage: string
  onPage: (page: number) => void
  /** The table of the current page. */
  children: (page: PageResponse<T>) => ReactNode
}

/** The loading, error and empty states of a paged list, its table and the pagination. */
export function PagedList<T>({ result, label, filtered, emptyMessage, noMatchMessage, onPage, children }: PagedListProps<T>) {
  if (result.status === 'error') {
    return <ErrorState error={result.error} onRetry={result.reload} />
  }
  const page = result.data
  if (!page) {
    return <LoadingState label={`Loading ${label}`} />
  }
  if (page.content.length === 0 && page.totalElements > 0) {
    return (
      <>
        <EmptyState message="This page does not exist." />
        <button type="button" onClick={() => onPage(0)}>
          Go to the first page
        </button>
      </>
    )
  }
  if (page.content.length === 0) {
    return <EmptyState message={filtered ? noMatchMessage : emptyMessage} />
  }
  return (
    <>
      {children(page)}
      <Pagination page={page.page} totalPages={page.totalPages} onChange={onPage} />
    </>
  )
}
