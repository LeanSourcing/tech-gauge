import { describe, expect, test } from 'vitest'
import { returnPath } from './returnPath'

describe('returnPath', () => {
  test('returns to a page of this application', () => {
    expect(returnPath({ from: '/seniority-levels?search=sen' })).toBe('/seniority-levels?search=sen')
  })

  test('never leaves the application', () => {
    for (const from of ['https://evil.example', '//evil.example', '/\\evil.example', 'seniority-levels', '', 42]) {
      expect(returnPath({ from })).toBe('/')
    }
  })

  test('goes home without a page to return to', () => {
    expect(returnPath(null)).toBe('/')
    expect(returnPath(undefined)).toBe('/')
    expect(returnPath({})).toBe('/')
  })
})
