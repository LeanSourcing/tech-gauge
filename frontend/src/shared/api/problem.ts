/** A field error in a problem detail (RFC 9457) from the backend. */
export interface FieldViolation {
  field: string
  message: string
}

export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  errors?: FieldViolation[]
}

/** The problem type of a 409 for a stale `version`: someone else saved the item first. */
export const STALE_VERSION_TYPE = 'urn:techgauge:problem:stale-version'

/** A failed API call. Status 0 means the server could not be reached. */
export class ApiError extends Error {
  readonly status: number
  readonly problem: ProblemDetail | null

  constructor(status: number, problem: ProblemDetail | null) {
    super(problem?.detail ?? (status === 0 ? 'The server could not be reached.' : `Request failed with status ${status}.`))
    this.name = 'ApiError'
    this.status = status
    this.problem = problem
  }
}

export interface FieldErrors {
  /** The first message for each of the given form fields. */
  byField: Record<string, string>
  /** Messages for fields that the form does not show. */
  other: string[]
}

/**
 * Splits the field errors of a failed request into those shown next to the form's fields and the rest. `fields` lists
 * the form's fields, named as in the request, or maps a backend path such as `tags[4]` or `content.rubric.score3` to
 * the form field that shows it (null when the form does not show it).
 */
export function fieldErrors(error: unknown, fields: readonly string[] | ((path: string) => string | null)): FieldErrors {
  const result: FieldErrors = { byField: {}, other: [] }
  if (!(error instanceof ApiError)) {
    return result
  }
  const formField = typeof fields === 'function' ? fields : (path: string) => (fields.includes(path) ? path : null)
  for (const violation of error.problem?.errors ?? []) {
    const field = formField(violation.field)
    if (field !== null) {
      result.byField[field] ??= violation.message
    } else {
      result.other.push(`${violation.field}: ${violation.message}`)
    }
  }
  return result
}

/** Whether the request failed because someone else saved the item first; reloading it is the way out. */
export function isStaleVersion(error: unknown): boolean {
  return error instanceof ApiError && error.status === 409 && error.problem?.type === STALE_VERSION_TYPE
}

/** A message for the user. Server errors never show the server's own text. */
export function errorMessage(error: unknown): string {
  if (!(error instanceof ApiError)) {
    return 'Something went wrong. Try again.'
  }
  if (error.status === 0) {
    return 'The server cannot be reached. Check your connection and try again.'
  }
  if (error.status >= 500) {
    return 'Something went wrong on the server. Try again later.'
  }
  if (error.status === 403) {
    return 'You do not have permission to do this.'
  }
  return error.problem?.detail ?? 'The request failed. Try again.'
}
