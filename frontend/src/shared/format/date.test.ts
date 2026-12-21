import { describe, expect, test } from 'vitest'
import { formatDate, formatDateTime } from './date'

describe('formatDateTime', () => {
  test("shows a backend instant in the browser's language and time zone, with date and time", () => {
    const value = '2026-12-20T13:06:00.709624Z'
    const expected = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium', timeStyle: 'short' }).format(new Date(value))

    expect(formatDateTime(value)).toBe(expected)
    expect(formatDateTime(value)).toMatch(/2026/)
    expect(formatDateTime(value)).not.toMatch(/Invalid/)
  })
})

describe('formatDate', () => {
  test("shows a date without time in the browser's language, on the same day in every time zone", () => {
    const expected = new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(new Date(2026, 11, 9))

    expect(formatDate('2026-12-09')).toBe(expected)
    expect(formatDate('2000-01-01')).toMatch(/2000/)
    expect(formatDate('2000-01-01')).not.toMatch(/1999/)
  })
})
