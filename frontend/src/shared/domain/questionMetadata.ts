/**
 * `QuestionType` and `QuestionDifficulty` from the backend. Shared because the question bank and interview templates
 * both show them, and features never import from each other.
 */
export const QUESTION_TYPES = ['THEORETICAL', 'CODING', 'SYSTEM_DESIGN', 'ARCHITECTURE_DECISION', 'BEHAVIORAL_LEADERSHIP'] as const
export type QuestionType = (typeof QUESTION_TYPES)[number]

export const TYPE_LABELS: Record<QuestionType, string> = {
  THEORETICAL: 'Theoretical',
  CODING: 'Coding',
  SYSTEM_DESIGN: 'System design',
  ARCHITECTURE_DECISION: 'Architecture decision',
  BEHAVIORAL_LEADERSHIP: 'Behavioral and leadership',
}

/** From easiest to hardest. */
export const DIFFICULTIES = ['BASIC', 'INTERMEDIATE', 'ADVANCED', 'EXPERT'] as const
export type QuestionDifficulty = (typeof DIFFICULTIES)[number]

export const DIFFICULTY_LABELS: Record<QuestionDifficulty, string> = {
  BASIC: 'Basic',
  INTERMEDIATE: 'Intermediate',
  ADVANCED: 'Advanced',
  EXPERT: 'Expert',
}
