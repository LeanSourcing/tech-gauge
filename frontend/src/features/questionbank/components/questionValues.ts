import {
  DURATION_MAX,
  DURATION_MIN,
  EXPECTED_ANSWER_MAX_LENGTH,
  FOLLOW_UP_MAX_LENGTH,
  MAX_SENIORITY_LEVELS,
  MAX_TAGS,
  PRACTICAL_SCENARIO_MAX_LENGTH,
  QUESTION_TEXT_MAX_LENGTH,
  RUBRIC_LEVEL_MAX_LENGTH,
  RUBRIC_SCORES,
  TAG_MAX_LENGTH,
  TAG_PATTERN,
  TITLE_MAX_LENGTH,
  type Question,
  type QuestionContentRequest,
  type QuestionDifficulty,
  type QuestionMetadataRequest,
  type QuestionRubric,
  type QuestionType,
  type QuestionVersion,
} from '../types'

/** The form's values, as typed. */
export interface MetadataValues {
  title: string
  competencyId: string
  type: QuestionType | ''
  difficulty: QuestionDifficulty | ''
  estimatedDurationMinutes: string
  seniorityLevelIds: string[]
  tags: string
}

/** A follow-up question; the key stays with it when it moves, for focus and errors. */
export interface FollowUp {
  key: string
  text: string
}

export interface ContentValues {
  questionText: string
  expectedAnswer: string
  rubric: QuestionRubric
  practicalScenario: string
  followUps: FollowUp[]
}

/** Errors by form field: the request's names, `rubric.scoreN`, and `followUp:<key>` for one follow-up question. */
export type FormErrors = Record<string, string>

const METADATA_FIELDS = ['title', 'competencyId', 'type', 'difficulty', 'estimatedDurationMinutes', 'seniorityLevelIds', 'tags']
const CONTENT_FIELDS = ['questionText', 'expectedAnswer', 'practicalScenario', 'followUpQuestions', ...RUBRIC_SCORES.map((score) => `rubric.${score}`)]

let lastKey = 0

export function followUp(text = ''): FollowUp {
  lastKey += 1
  return { key: `follow-up-${lastKey}`, text }
}

export function followUpField(key: string): string {
  return `followUp:${key}`
}

export function initialMetadata(question?: Question): MetadataValues {
  return {
    title: question?.title ?? '',
    competencyId: question ? String(question.competency.id) : '',
    type: question?.type ?? '',
    difficulty: question?.difficulty ?? '',
    estimatedDurationMinutes: question ? String(question.estimatedDurationMinutes) : '',
    seniorityLevelIds: question?.seniorityLevels.map((level) => String(level.id)) ?? [],
    tags: question?.tags.join(', ') ?? '',
  }
}

export function initialContent(version?: QuestionVersion): ContentValues {
  return {
    questionText: version?.questionText ?? '',
    expectedAnswer: version?.expectedAnswer ?? '',
    rubric: version?.rubric ?? { score1: '', score2: '', score3: '', score4: '', score5: '' },
    practicalScenario: version?.practicalScenario ?? '',
    followUps: version?.followUpQuestions.map((text) => followUp(text)) ?? [],
  }
}

/** Tags separated by commas or spaces, in lowercase and without repeats, with the first problem found. */
export function parseTags(text: string): { tags: string[]; error: string | null } {
  const tags = [...new Set(text.split(/[\s,]+/).filter(Boolean).map((tag) => tag.toLowerCase()))]
  const tooLong = tags.find((tag) => tag.length > TAG_MAX_LENGTH)
  const invalid = tags.find((tag) => !TAG_PATTERN.test(tag))
  let error: string | null = null
  if (tags.length > MAX_TAGS) {
    error = `Use at most ${MAX_TAGS} tags; there are ${tags.length}.`
  } else if (tooLong) {
    error = `"${tooLong}" is longer than ${TAG_MAX_LENGTH} characters.`
  } else if (invalid) {
    error = `"${invalid}" is not a valid tag. Use letters and digits, with single hyphens between words.`
  }
  return { tags, error }
}

function checkText(errors: FormErrors, field: string, value: string, max: number, required: string | null) {
  const text = value.trim()
  if (required && !text) {
    errors[field] = required
  } else if (text.length > max) {
    errors[field] = `Use at most ${max} characters; there are ${text.length}.`
  }
}

export function validateMetadata(values: MetadataValues): FormErrors {
  const errors: FormErrors = {}
  checkText(errors, 'title', values.title, TITLE_MAX_LENGTH, 'Enter a title.')
  if (!values.competencyId) {
    errors.competencyId = 'Choose a competency.'
  }
  if (!values.type) {
    errors.type = 'Choose a question type.'
  }
  if (!values.difficulty) {
    errors.difficulty = 'Choose a difficulty.'
  }
  const minutes = values.estimatedDurationMinutes.trim()
  if (!/^\d+$/.test(minutes) || Number(minutes) < DURATION_MIN || Number(minutes) > DURATION_MAX) {
    errors.estimatedDurationMinutes = `Enter a whole number of minutes from ${DURATION_MIN} to ${DURATION_MAX}.`
  }
  if (values.seniorityLevelIds.length === 0) {
    errors.seniorityLevelIds = 'Choose at least one seniority level.'
  } else if (values.seniorityLevelIds.length > MAX_SENIORITY_LEVELS) {
    errors.seniorityLevelIds = `Choose at most ${MAX_SENIORITY_LEVELS} seniority levels.`
  }
  const { error } = parseTags(values.tags)
  if (error) {
    errors.tags = error
  }
  return errors
}

export function validateContent(values: ContentValues): FormErrors {
  const errors: FormErrors = {}
  checkText(errors, 'questionText', values.questionText, QUESTION_TEXT_MAX_LENGTH, 'Enter the question text.')
  checkText(errors, 'expectedAnswer', values.expectedAnswer, EXPECTED_ANSWER_MAX_LENGTH, 'Enter the expected answer.')
  RUBRIC_SCORES.forEach((score, index) =>
    checkText(errors, `rubric.${score}`, values.rubric[score], RUBRIC_LEVEL_MAX_LENGTH, `Describe an answer that scores ${index + 1}.`),
  )
  checkText(errors, 'practicalScenario', values.practicalScenario, PRACTICAL_SCENARIO_MAX_LENGTH, null)
  for (const item of values.followUps) {
    checkText(errors, followUpField(item.key), item.text, FOLLOW_UP_MAX_LENGTH, 'Enter the follow-up question or remove it.')
  }
  return errors
}

export function toMetadataRequest(values: MetadataValues): QuestionMetadataRequest {
  return {
    title: values.title.trim(),
    competencyId: Number(values.competencyId),
    type: values.type as QuestionType,
    difficulty: values.difficulty as QuestionDifficulty,
    estimatedDurationMinutes: Number(values.estimatedDurationMinutes.trim()),
    seniorityLevelIds: values.seniorityLevelIds.map(Number),
    tags: parseTags(values.tags).tags,
  }
}

export function toContentRequest(values: ContentValues): QuestionContentRequest {
  const rubric = Object.fromEntries(RUBRIC_SCORES.map((score) => [score, values.rubric[score].trim()])) as unknown as QuestionRubric
  return {
    questionText: values.questionText.trim(),
    expectedAnswer: values.expectedAnswer.trim(),
    rubric,
    practicalScenario: values.practicalScenario.trim() || null,
    followUpQuestions: values.followUps.map((item) => item.text.trim()),
  }
}

/**
 * The form field that shows a backend error (FRN-04 Q8): `tags[4]` goes to the tags, `content.rubric.score3` to that
 * score, and `content.followUpQuestions[2]` to the follow-up question that was third when the form was sent.
 */
export function formFieldOf(path: string, sentFollowUps: readonly FollowUp[]): string | null {
  const indexed = /^(seniorityLevelIds|tags)\[\d+\]$/.exec(path)
  if (indexed) {
    return indexed[1]
  }
  if (METADATA_FIELDS.includes(path)) {
    return path
  }
  if (!path.startsWith('content.')) {
    return null
  }
  const field = path.slice('content.'.length)
  const item = /^followUpQuestions\[(\d+)\]$/.exec(field)
  if (item) {
    const sent = sentFollowUps[Number(item[1])]
    return sent ? followUpField(sent.key) : 'followUpQuestions'
  }
  return CONTENT_FIELDS.includes(field) ? field : null
}
