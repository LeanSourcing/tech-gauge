import { describe, expect, test } from 'vitest'
import { formatDate, formatDateTime, formatDayOf, isDay, startOfDay } from './date'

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

describe('formatDayOf', () => {
  test("shows the day of a backend instant in the browser's language and time zone, without the time", () => {
    // Midday UTC is the 18th from New York to Kolkata
    const value = '2026-12-18T12:00:00Z'

    expect(formatDayOf(value)).toBe(new Intl.DateTimeFormat(undefined, { dateStyle: 'medium' }).format(new Date(value)))
    expect(formatDayOf(value)).toMatch(/18/)
    expect(formatDayOf(value)).not.toMatch(/12:00|:/)
  })
})

describe('isDay', () => {
  test('accepts real calendar days of four-digit years only', () => {
    expect(['2026-12-22', '2028-02-29', '1900-01-01', '9998-12-31'].every(isDay)).toBe(true)
    expect(['2026-02-29', '2026-13-01', '0099-01-01', '1899-12-31', '9999-12-31', '2026-1-01', '', 'yesterday'].some(isDay)).toBe(false)
  })
})

describe('startOfDay', () => {
  test("gives the start of the day in the browser's time zone, or of a later day", () => {
    expect(startOfDay('2026-12-25')).toBe(new Date(2026, 11, 25).toISOString())
    expect(startOfDay('2026-12-31', 1)).toBe(new Date(2027, 0, 1).toISOString())
    // Local midnight of each day, also on days when the clock changes
    for (const day of ['2026-03-29', '2026-10-25', '2026-03-08', '2026-11-01']) {
      const start = new Date(startOfDay(day))
      expect([start.getFullYear(), start.getMonth() + 1, start.getDate(), start.getHours(), start.getMinutes()]).toEqual([
        ...day.split('-').map(Number),
        0,
        0,
      ])
    }
  })
})
