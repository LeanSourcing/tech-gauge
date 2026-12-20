import { describe, expect, test } from 'vitest'
import { ApiError, errorMessage, fieldErrors, isStaleVersion, STALE_VERSION_TYPE } from './problem'

const invalid = new ApiError(400, {
  detail: 'The request contains invalid data.',
  errors: [
    { field: 'name', message: 'must not be blank' },
    { field: 'name', message: 'is too long' },
    { field: 'rubric[1].description', message: 'is required' },
  ],
})

describe('fieldErrors', () => {
  test('keeps the first message per form field and lists the others', () => {
    expect(fieldErrors(invalid, ['name', 'code'])).toEqual({
      byField: { name: 'must not be blank' },
      other: ['rubric[1].description: is required'],
    })
  })

  test('maps backend paths to the form fields that show them', () => {
    const nested = new ApiError(400, {
      errors: [
        { field: 'tags[4]', message: 'is too long' },
        { field: 'content.rubric.score3', message: 'must not be blank' },
        { field: 'version', message: 'must not be null' },
      ],
    })
    const toField = (path: string) => (path.startsWith('tags[') ? 'tags' : path.startsWith('content.') ? path.slice(8) : null)

    expect(fieldErrors(nested, toField)).toEqual({
      byField: { tags: 'is too long', 'rubric.score3': 'must not be blank' },
      other: ['version: must not be null'],
    })
  })

  test('is empty for other errors', () => {
    expect(fieldErrors(new Error('x'), ['name'])).toEqual({ byField: {}, other: [] })
    expect(fieldErrors(new ApiError(409, { detail: 'Conflict' }), ['name'])).toEqual({ byField: {}, other: [] })
  })
})

describe('errorMessage', () => {
  test.each([
    [new ApiError(0, null), 'The server cannot be reached. Check your connection and try again.'],
    [new ApiError(500, { detail: 'NullPointerException at line 42' }), 'Something went wrong on the server. Try again later.'],
    [new ApiError(403, { detail: 'Access is denied.' }), 'You do not have permission to do this.'],
    [new ApiError(401, { detail: 'Invalid email or password.' }), 'Invalid email or password.'],
    [new ApiError(404, null), 'The request failed. Try again.'],
    [new TypeError('x is undefined'), 'Something went wrong. Try again.'],
  ])('%s', (error, message) => {
    expect(errorMessage(error)).toBe(message)
  })
})

describe('isStaleVersion', () => {
  test('recognizes only the stale-version conflict', () => {
    expect(isStaleVersion(new ApiError(409, { type: STALE_VERSION_TYPE, detail: 'Changed by someone else.' }))).toBe(true)
    expect(isStaleVersion(new ApiError(409, { detail: 'A level with code X already exists.' }))).toBe(false)
    expect(isStaleVersion(new ApiError(409, null))).toBe(false)
    expect(isStaleVersion(new ApiError(400, { type: STALE_VERSION_TYPE }))).toBe(false)
    expect(isStaleVersion(new Error('other'))).toBe(false)
  })
})
