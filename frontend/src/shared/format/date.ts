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

const CALENDAR_DAY = /^(\d{4})-(\d{2})-(\d{2})$/

/**
 * Whether text from the address is a calendar day (`YYYY-MM-DD`). Years 1900-9998 only: `Date` reads years below 100
 * as 19xx, and the day after 9999-12-31 has a five-digit year.
 */
export function isDay(value: string): boolean {
  const match = CALENDAR_DAY.exec(value)
  if (!match) {
    return false
  }
  const [year, month, day] = match.slice(1).map(Number)
  if (year < 1900 || year > 9998) {
    return false
  }
  const date = new Date(Date.UTC(year, month - 1, day))
  return date.getUTCFullYear() === year && date.getUTCMonth() === month - 1 && date.getUTCDate() === day
}

/**
 * The start of a calendar day in the browser's time zone, as an instant, for the date filters: the backend filters
 * by instants. `days` moves to a later day, so the end of a range is the start of the day after it.
 */
export function startOfDay(value: string, days = 0): string {
  const [year, month, day] = value.split('-').map(Number)
  return new Date(year, month - 1, day + days).toISOString()
}
