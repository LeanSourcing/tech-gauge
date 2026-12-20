import { describe, expect, test } from 'vitest'
import { QUESTION_STATUSES, STATUS_TONES } from './types'

describe('STATUS_TONES', () => {
  test('shows an active question in green, a draft in amber and an archived question in grey', () => {
    expect(STATUS_TONES).toEqual({ ACTIVE: 'success', DRAFT: 'warning', ARCHIVED: 'neutral' })
    expect(Object.keys(STATUS_TONES).sort()).toEqual([...QUESTION_STATUSES].sort())
  })
})
