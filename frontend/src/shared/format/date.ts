const DATE_TIME = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' })

/** A date and time from the backend (ISO 8601, UTC), in the browser's language and time zone. */
export function formatDateTime(value: string): string {
  return DATE_TIME.format(new Date(value))
}
