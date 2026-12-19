/** One page of a collection, as returned by every list endpoint. Pages are numbered from 0. */
export interface PageResponse<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}
