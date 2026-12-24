const DATE_TIME = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

/** A date and time from the backend (ISO 8601, UTC), in the browser's language and time zone. */
export function formatDateTime(value: string): string {
  return DATE_TIME.format(new Date(value))
}

const DAY = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' })

/** The day of an instant from the backend, in the browser's language and time zone, without the time. */
export function formatDayOf(value: string): string {
  return DAY.format(new Date(value))
}

const DATE = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeZone: 'UTC' })

/**
 * A date without time from the backend (`YYYY-MM-DD`), in the browser's language. The date is the same in every time
 * zone: it is formatted as a UTC day, so 2026-12-09 never shows as the 8th.
 */
export function formatDate(value: string): string {
  const [year, month, day] = value.split('-').map(Number)
  return DATE.format(new Date(Date.UTC(year, month - 1, day)))
}
