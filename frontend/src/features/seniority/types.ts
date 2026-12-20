/** `SeniorityLevelResponse` from the backend. */
export interface SeniorityLevel {
  id: number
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

/** `UpdateSeniorityLevelRequest`: replaces the editable fields; a `null` description clears it. */
export interface UpdateSeniorityLevelRequest {
  name: string
  description: string | null
  displayOrder: number
  version: number
}

/** `CreateSeniorityLevelRequest`. The code cannot change after creation. */
export interface CreateSeniorityLevelRequest {
  code: string
  name: string
  description: string | null
  displayOrder: number
}

export const CODE_MAX_LENGTH = 50
export const NAME_MAX_LENGTH = 100
export const DESCRIPTION_MAX_LENGTH = 2000
/** As checked by the backend: an uppercase letter, then uppercase letters, digits and underscores. */
export const CODE_PATTERN = /^[A-Z][A-Z0-9_]*$/
