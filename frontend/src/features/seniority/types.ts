/** `SeniorityLevelResponse` from the backend. */
export interface SeniorityLevel {
  id: string
  code: string
  name: string
  description: string | null
  displayOrder: number
  active: boolean
  version: number
}

export interface SeniorityLevelQuery {
  search?: string
  active?: boolean
  /** Starts at 0. */
  page: number
}
