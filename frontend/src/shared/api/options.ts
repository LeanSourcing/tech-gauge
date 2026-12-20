import type { PageResponse } from './pagination'

/** An item to choose in a select or a checkbox group. */
export interface Option {
  id: string
  name: string
}

/** Options for a select. `truncated` means that there are more than could be loaded. */
export interface Options<T extends Option> {
  items: T[]
  truncated: boolean
}

/** The largest page the backend returns. Enough for seniority levels and competencies for the foreseeable future. */
export const OPTIONS_PAGE_SIZE = 100

export function toOptions<S, T extends Option>(page: PageResponse<S>, map: (item: S) => T): Options<T> {
  return { items: page.content.map(map), truncated: page.totalElements > page.content.length }
}
