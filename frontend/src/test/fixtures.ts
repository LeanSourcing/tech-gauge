import type { PageResponse } from '../shared/api/pagination'
import type { CurrentUser, TokenResponse } from '../features/auth/types'
import type { Competency } from '../features/competency/types'
import type { EngineeringRole } from '../features/engineeringrole/types'
import type { Question } from '../features/questionbank/types'
import type { SeniorityLevel } from '../features/seniority/types'

export function currentUser(overrides: Partial<CurrentUser> = {}): CurrentUser {
  return {
    id: '00000000-0000-0000-0000-000000000001',
    email: 'ada@example.com',
    firstName: 'Ada',
    lastName: 'Lovelace',
    roles: ['HR'],
    mustChangePassword: false,
    ...overrides,
  }
}

export function tokens(accessToken = 'token-1', user: Partial<CurrentUser> = {}): TokenResponse {
  return { accessToken, tokenType: 'Bearer', expiresIn: 900, user: currentUser(user) }
}

export function seniorityLevel(overrides: Partial<SeniorityLevel> = {}): SeniorityLevel {
  return {
    id: '00000000-0000-0000-0000-0000000000a1',
    code: 'SENIOR',
    name: 'Senior',
    description: 'Works independently',
    displayOrder: 3,
    active: true,
    version: 0,
    ...overrides,
  }
}

export function page<T>(content: T[], pageNumber = 0, totalPages = 1): PageResponse<T> {
  return { content, page: pageNumber, size: 20, totalElements: content.length, totalPages }
}

export function competency(overrides: Partial<Competency> = {}): Competency {
  return {
    id: '00000000-0000-0000-0000-0000000000c1',
    name: 'Java and JVM',
    description: 'Language and runtime',
    category: 'BACKEND',
    evaluationCriteria: 'Explains garbage collection trade-offs.',
    active: true,
    version: 0,
    ...overrides,
  }
}

export function engineeringRole(overrides: Partial<EngineeringRole> = {}): EngineeringRole {
  return {
    id: '00000000-0000-0000-0000-0000000000e1',
    name: 'Senior Backend Developer',
    description: 'Builds services',
    seniorityLevel: { id: '00000000-0000-0000-0000-0000000000a1', code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true },
    defaultDurationMinutes: 90,
    active: false,
    version: 0,
    totalWeight: 0,
    competencies: [],
    ...overrides,
  }
}

export function question(overrides: Partial<Question> = {}): Question {
  return {
    id: '00000000-0000-0000-0000-0000000000f1',
    title: 'Garbage collection',
    competency: { id: '00000000-0000-0000-0000-0000000000c1', name: 'Java and JVM', category: 'BACKEND', active: true },
    type: 'THEORETICAL',
    difficulty: 'ADVANCED',
    estimatedDurationMinutes: 10,
    seniorityLevels: [{ id: '00000000-0000-0000-0000-0000000000a1', code: 'SENIOR', name: 'Senior', displayOrder: 3, active: true }],
    tags: ['gc', 'jvm'],
    status: 'DRAFT',
    currentVersionNumber: 1,
    version: 0,
    createdAt: '2026-12-01T09:00:00Z',
    updatedAt: '2026-12-02T10:30:00Z',
    currentVersion: {
      id: '00000000-0000-0000-0000-0000000000f2',
      versionNumber: 1,
      questionText: 'How does the G1 collector decide what to collect?',
      expectedAnswer: 'Regions with the most garbage first.',
      rubric: { score1: 'No idea.', score2: 'Knows GC exists.', score3: 'Knows generations.', score4: 'Knows regions.', score5: 'Explains trade-offs.' },
      practicalScenario: null,
      followUpQuestions: ['What about ZGC?'],
      createdAt: '2026-12-01T09:00:00Z',
    },
    ...overrides,
  }
}
