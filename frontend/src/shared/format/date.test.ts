import { describe, expect, test } from 'vitest'
import { formatDateTime } from './date'

describe('formatDateTime', () => {
  test("shows a backend instant in the browser's language and time zone, with date and time", () => {
    const value = '2026-12-20T13:06:00.709624Z'
    const expected = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))

    expect(formatDateTime(value)).toBe(expected)
    expect(formatDateTime(value)).toMatch(/2026/)
    expect(formatDateTime(value)).not.toMatch(/Invalid/)
  })
})
