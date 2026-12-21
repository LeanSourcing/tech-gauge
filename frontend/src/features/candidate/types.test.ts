import { describe, expect, test } from 'vitest'
import { APPLICATION_STATUS_CHANGES, isFinal, isOpen, isWebAddress, today } from './types'

describe('today', () => {
  test("is the browser's date, also late in the evening and at the turn of the year", () => {
    expect(today(new Date(2026, 0, 5, 23, 59))).toBe('2026-01-05')
    expect(today(new Date(2026, 11, 31, 0, 0))).toBe('2026-12-31')
    expect(today(new Date(2000, 0, 1, 12, 0))).toBe('2000-01-01')
  })
})

describe('application statuses', () => {
  test('new, in process and on hold are open; the others are final', () => {
    expect((['NEW', 'IN_PROCESS', 'ON_HOLD'] as const).every(isOpen)).toBe(true)
    expect((['HIRED', 'REJECTED', 'WITHDRAWN'] as const).every(isFinal)).toBe(true)
    expect(APPLICATION_STATUS_CHANGES.NEW).not.toContain('HIRED')
  })
})

describe('isWebAddress', () => {
  test('accepts http and https addresses only', () => {
    expect(isWebAddress('https://example.com')).toBe(true)
    expect(isWebAddress('javascript:alert(1)')).toBe(false)
    expect(isWebAddress('https://exa mple.com')).toBe(false)
  })
})
