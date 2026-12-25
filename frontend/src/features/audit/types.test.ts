import { describe, expect, test } from 'vitest'
import { AUDIT_ACTIONS, AUDIT_ENTITY_TYPES, actionLabel, actorName, detailLines, entityLabel, recordPath, words } from './types'

describe('the audit codes (O6)', () => {
  test("lists the backend's 40 actions and 11 record types, each action with a label of its own", () => {
    expect(AUDIT_ACTIONS).toHaveLength(40)
    expect(AUDIT_ENTITY_TYPES).toHaveLength(11)
    expect(new Set(AUDIT_ACTIONS.map((action) => action.code)).size).toBe(40)
    expect(new Set(AUDIT_ACTIONS.map((action) => action.label)).size).toBe(40)
    expect(new Set(AUDIT_ACTIONS.map((action) => action.entityType))).toEqual(new Set(AUDIT_ENTITY_TYPES))
  })

  test('shows a code it does not know as it is', () => {
    expect(actionLabel('CANDIDATE_UPDATED')).toBe('Candidate updated')
    expect(actionLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
    expect(entityLabel('INTERVIEW_TEMPLATE')).toBe('Interview template')
    expect(entityLabel('SOMETHING_NEW')).toBe('SOMETHING_NEW')
  })

  test("links only the catalogue's records, whose pages technical administrators can open", () => {
    expect(recordPath('QUESTION', 20)).toBe('/questions/20')
    expect(recordPath('SENIORITY_LEVEL', 3)).toBe('/seniority-levels/3')
    expect(recordPath('INTERVIEW_TEMPLATE', 8)).toBe('/interview-templates/8')
    for (const type of ['USER', 'CANDIDATE', 'CANDIDATE_APPLICATION', 'INTERVIEW', 'EVALUATION', 'HIRING_DECISION']) {
      expect(recordPath(type, 1)).toBeNull()
    }
  })

  test('names the application when nobody acted', () => {
    expect(actorName({ id: 1, firstName: 'Ada', lastName: 'Lovelace' })).toBe('Ada Lovelace')
    expect(actorName(null)).toBe('The application')
  })
})

describe('the details as text (O5)', () => {
  test('puts field names into words', () => {
    expect(words('internalNotes')).toBe('internal notes')
    expect(words('interviewerIds')).toBe('interviewer IDs')
    expect(words('candidateApplicationId')).toBe('candidate application ID')
    expect(words('phone')).toBe('phone')
  })

  test('shows no lines without details', () => {
    expect(detailLines(null)).toEqual([])
    expect(detailLines({})).toEqual([])
  })

  test('names the changed fields', () => {
    expect(detailLines({ changed: ['phone', 'internalNotes'] })).toEqual(['Changed: phone, internal notes'])
  })

  test('shows a status from and to, true and false as active and inactive, and lists of codes', () => {
    expect(detailLines({ from: 'NEW', to: 'IN_PROCESS', candidateId: 7 })).toEqual(['From NEW to IN_PROCESS', 'Candidate ID: 7'])
    expect(detailLines({ from: true, to: false })).toEqual(['From active to inactive'])
    expect(detailLines({ from: ['HR'], to: ['HR', 'TECHNICAL_ADMIN'] })).toEqual(['From HR to HR, TECHNICAL_ADMIN'])
    expect(detailLines({ from: [], to: ['HR'] })).toEqual(['From none to HR'])
  })

  test('shows the IDs added, removed and changed in a list and whether it was reordered, leaving out empty lists', () => {
    expect(detailLines({ added: [3, 5], removed: [], changed: [9], reordered: true })).toEqual([
      'Added: 3, 5',
      'Changed: 9',
      'Reordered',
    ])
    expect(detailLines({ added: [], removed: [2], changed: [], reordered: false })).toEqual(['Removed: 2'])
  })

  test('names what the IDs are, by action', () => {
    expect(detailLines({ added: [3], removed: [], changed: [9], reordered: false }, 'ROLE_COMPETENCIES_CHANGED')).toEqual([
      'Competencies added: 3',
      'Competencies changed: 9',
    ])
    expect(detailLines({ added: [], removed: [41], changed: [], reordered: true }, 'TEMPLATE_QUESTIONS_CHANGED')).toEqual([
      'Questions removed: 41',
      'Reordered',
    ])
    expect(detailLines({ added: [141], removed: [142] }, 'INTERVIEWERS_CHANGED')).toEqual(['Interviewers added: 141', 'Interviewers removed: 142'])
    expect(detailLines({ added: [5] }, 'HIRING_MANAGERS_CHANGED')).toEqual(['Hiring managers added: 5'])
    // Changed fields are field names, whatever the action
    expect(detailLines({ changed: ['name'] }, 'TEMPLATE_UPDATED')).toEqual(['Changed: name'])
  })

  test('shows a missing value as none and a nested value as JSON', () => {
    expect(detailLines({ from: null, to: 'ACTIVE' })).toEqual(['From none to ACTIVE'])
    expect(detailLines({ extra: { a: 1 } })).toEqual(['Extra: {"a":1}'])
  })

  test('shows any other key as it is', () => {
    expect(detailLines({ interviewerIds: [141, 142], decision: 'NO_HIRE', seniorityLevelIds: [] })).toEqual([
      'Interviewer IDs: 141, 142',
      'Decision: NO_HIRE',
      'Seniority level IDs: none',
    ])
  })
})
