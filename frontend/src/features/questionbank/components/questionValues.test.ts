import { describe, expect, test } from 'vitest'
import {
  followUp,
  followUpField,
  formFieldOf,
  initialContent,
  initialMetadata,
  parseTags,
  toContentRequest,
  validateContent,
  validateMetadata,
} from './questionValues'

describe('parseTags', () => {
  test('splits on commas and spaces, lowercases and removes repeats', () => {
    expect(parseTags(' Java-GC, gc  jvm,,GC ')).toEqual({ tags: ['java-gc', 'gc', 'jvm'], error: null })
    expect(parseTags('')).toEqual({ tags: [], error: null })
  })

  test('reports too many, too long and malformed tags', () => {
    expect(parseTags('a b c d e f g h i j k').error).toBe('Use at most 10 tags; there are 11.')
    expect(parseTags('x'.repeat(51)).error).toBe(`"${'x'.repeat(51)}" is longer than 50 characters.`)
    expect(parseTags('java--gc').error).toBe('"java--gc" is not a valid tag. Use letters and digits, with single hyphens between words.')
    expect(parseTags('c#').error).toMatch(/^"c#" is not a valid tag/)
  })
})

describe('validation', () => {
  test('requires the metadata and checks the duration and the levels', () => {
    expect(validateMetadata({ ...initialMetadata(), estimatedDurationMinutes: '121' })).toEqual({
      title: 'Enter a title.',
      competencyId: 'Choose a competency.',
      type: 'Choose a question type.',
      difficulty: 'Choose a difficulty.',
      estimatedDurationMinutes: 'Enter a whole number of minutes from 1 to 120.',
      seniorityLevelIds: 'Choose at least one seniority level.',
    })
  })

  test('requires the content and every rubric score, and checks follow-ups and limits', () => {
    const empty = followUp('  ')
    const errors = validateContent({ ...initialContent(), expectedAnswer: 'x'.repeat(8001), followUps: [empty] })
    expect(errors).toEqual({
      questionText: 'Enter the question text.',
      expectedAnswer: 'Use at most 8000 characters; there are 8001.',
      'rubric.score1': 'Describe an answer that scores 1.',
      'rubric.score2': 'Describe an answer that scores 2.',
      'rubric.score3': 'Describe an answer that scores 3.',
      'rubric.score4': 'Describe an answer that scores 4.',
      'rubric.score5': 'Describe an answer that scores 5.',
      [followUpField(empty.key)]: 'Enter the follow-up question or remove it.',
    })
  })

  test('sends trimmed content and no practical scenario when it is empty', () => {
    const request = toContentRequest({
      questionText: ' Q ',
      expectedAnswer: ' A ',
      rubric: { score1: ' 1 ', score2: '2', score3: '3', score4: '4', score5: '5' },
      practicalScenario: '  ',
      followUps: [followUp(' F ')],
    })
    expect(request).toEqual({
      questionText: 'Q',
      expectedAnswer: 'A',
      rubric: { score1: '1', score2: '2', score3: '3', score4: '4', score5: '5' },
      practicalScenario: null,
      followUpQuestions: ['F'],
    })
  })
})

describe('formFieldOf', () => {
  const sent = [followUp('first'), followUp('second')]

  test.each([
    ['title', 'title'],
    ['tags[3]', 'tags'],
    ['seniorityLevelIds[1]', 'seniorityLevelIds'],
    ['seniorityLevelIds', 'seniorityLevelIds'],
    ['content.questionText', 'questionText'],
    ['content.rubric.score3', 'rubric.score3'],
    ['content.followUpQuestions', 'followUpQuestions'],
    ['content.followUpQuestions[1]', followUpField(sent[1].key)],
    ['content.followUpQuestions[7]', 'followUpQuestions'],
    ['content.rubric', null],
    ['version', null],
  ])('%s', (path, field) => {
    expect(formFieldOf(path, sent)).toBe(field)
  })
})
