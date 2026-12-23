import { describe, expect, test } from 'vitest'
import { missingForSubmission, type EvaluatedCompetency, type EvaluatedQuestion, type EvaluationDraft, type QuestionMarkDraft } from './types'

/** What the screen lists before a submission, as the backend checks it (D5, K6; review of Step 42). */

const JAVA: EvaluatedCompetency = { competencyId: 1, name: 'Java', calculated: true }
const DESIGN: EvaluatedCompetency = { competencyId: 2, name: 'Design', calculated: true }
const LEADERSHIP: EvaluatedCompetency = { competencyId: 3, name: 'Leadership', calculated: false }
const COMPETENCIES = [JAVA, DESIGN, LEADERSHIP]

const QUESTIONS: EvaluatedQuestion[] = [
  { questionId: 11, number: 1, title: 'GC', competencyId: 1 },
  { questionId: 12, number: 2, title: 'Streams', competencyId: 1 },
  { questionId: 13, number: 3, title: 'Records', competencyId: 1 },
  { questionId: 21, number: 4, title: 'URL shortener', competencyId: 2 },
  { questionId: 99, number: 5, title: 'Orphan', competencyId: 77 },
]

type Mark = Partial<Pick<QuestionMarkDraft, 'score' | 'notAsked'>>

function draft(marks: Record<number, Mark>, leadership: number | null = 3, rest: Partial<EvaluationDraft> = {}): EvaluationDraft {
  return {
    recommendation: 'YES',
    generalFeedback: 'Solid.',
    strengths: '',
    weaknesses: '',
    scores: COMPETENCIES.map(({ competencyId, calculated }) => ({ competencyId, score: competencyId === 3 ? leadership : null, evidence: '', calculated })),
    questions: QUESTIONS.map(({ questionId }) => ({ questionId, score: null, notAsked: false, note: '', ...marks[questionId] })),
    ...rest,
  }
}

const ALL: Record<number, Mark> = { 11: { score: 4 }, 12: { score: 3 }, 13: { notAsked: true }, 21: { score: 2 }, 99: { notAsked: true } }

describe('missingForSubmission', () => {
  test('nothing when every question is scored or not asked, every competency has a score and the texts are there', () => {
    expect(missingForSubmission(draft(ALL), COMPETENCIES, QUESTIONS)).toEqual([])
  })

  test('counts the unmarked questions by competency, one and several, with their steps, in the competencies order', () => {
    const items = missingForSubmission(draft({ ...ALL, 11: {}, 12: {}, 21: {}, 99: {} }), COMPETENCIES, QUESTIONS)
    expect(items).toEqual([
      { label: 'a score or "Not asked" for 2 questions of Java', step: 1 },
      { label: 'a score or "Not asked" for 1 question of Design', step: 2 },
      { label: 'a score or "Not asked" for 1 question among the other questions', step: 'others' },
    ])
  })

  test('a note alone does not mark a question', () => {
    const marks = { ...ALL, 21: {} }
    const withNote = draft(marks)
    withNote.questions = withNote.questions.map((question) => (question.questionId === 21 ? { ...question, note: 'Ran out of time.' } : question))
    expect(missingForSubmission(withNote, COMPETENCIES, QUESTIONS).map((item) => item.label)).toEqual(['a score or "Not asked" for 1 question of Design'])
  })

  test('a scored question where all are not asked; the unmarked ones first, as long as there are any', () => {
    const allNotAsked = { ...ALL, 11: { notAsked: true }, 12: { notAsked: true } }
    expect(missingForSubmission(draft(allNotAsked), COMPETENCIES, QUESTIONS)).toEqual([{ label: 'a scored question for Java', step: 1 }])
    expect(missingForSubmission(draft({ ...allNotAsked, 13: {} }), COMPETENCIES, QUESTIONS)).toEqual([
      { label: 'a score or "Not asked" for 1 question of Java', step: 1 },
    ])
  })

  test('the score of a competency without questions, also without a score row; never a calculated score of the draft', () => {
    expect(missingForSubmission(draft(ALL, null), COMPETENCIES, QUESTIONS)).toEqual([{ label: 'a score for Leadership', step: 3 }])
    const noRow = draft(ALL)
    noRow.scores = noRow.scores.filter((score) => score.competencyId !== 3)
    expect(missingForSubmission(noRow, COMPETENCIES, QUESTIONS)).toEqual([{ label: 'a score for Leadership', step: 3 }])
    // The calculated scores are still empty (not yet saved): the questions decide, not the last calculation
    expect(missingForSubmission(draft(ALL), COMPETENCIES, QUESTIONS).some((item) => item.label.includes('Java'))).toBe(false)
  })

  test('only the recommendation and the general feedback, without a step; spaces are no feedback', () => {
    expect(missingForSubmission(draft(ALL, 3, { recommendation: '', generalFeedback: '   ' }), COMPETENCIES, QUESTIONS)).toEqual([
      { label: 'a recommendation', step: null },
      { label: 'general feedback', step: null },
    ])
  })
})
