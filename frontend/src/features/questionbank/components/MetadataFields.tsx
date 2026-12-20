import { ErrorState } from '../../../shared/components/ErrorState'
import { CheckboxGroupField, FormField, SelectField, TextAreaField } from '../../../shared/components/FormField'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { listCompetencyOptions, listSeniorityLevelOptions } from '../api'
import {
  DIFFICULTIES,
  DIFFICULTY_LABELS,
  DURATION_MAX,
  DURATION_MIN,
  MAX_TAGS,
  QUESTION_TYPES,
  TITLE_MAX_LENGTH,
  TYPE_LABELS,
  type Question,
  type QuestionDifficulty,
  type QuestionType,
} from '../types'
import type { FormErrors, MetadataValues } from './questionValues'

interface MetadataFieldsProps {
  values: MetadataValues
  errors: FormErrors
  onChange: (changes: Partial<MetadataValues>) => void
  /** The question being edited: its competency and levels stay selectable after they were deactivated. */
  question?: Question
}

/**
 * The question's metadata. Only active competencies and seniority levels can be newly selected (D11 of QBK). The
 * question's own competency and levels are always offered, also when they were deactivated or are not among the
 * first 100 loaded; levels are in display order.
 */
export function MetadataFields({ values, errors, onChange, question }: MetadataFieldsProps) {
  const competencies = useAsync((signal) => listCompetencyOptions(true, signal), 'active-competencies')
  const levels = useAsync((signal) => listSeniorityLevelOptions(true, signal), 'active-levels')
  const loadedCompetencies = competencies.data?.items ?? []
  const ownCompetency =
    question && !loadedCompetencies.some((item) => item.id === question.competency.id) ? question.competency : null
  const loadedLevels = levels.data?.items ?? []
  const levelOptions = [
    ...loadedLevels,
    ...(question?.seniorityLevels.filter((level) => !loadedLevels.some((item) => item.id === level.id)) ?? []),
  ]
    .sort((first, second) => first.displayOrder - second.displayOrder)
    .map((level) => ({ value: String(level.id), label: level.active ? level.name : `${level.name} (inactive)` }))

  return (
    <>
      <FormField
        label="Title"
        name="title"
        hint="A short name for the question bank; candidates do not see it."
        maxLength={TITLE_MAX_LENGTH}
        value={values.title}
        onChange={(event) => onChange({ title: event.target.value })}
        error={errors.title}
      />
      {competencies.status === 'error' ? (
        <ErrorState error={competencies.error} onRetry={competencies.reload} />
      ) : (
        <SelectField
          label="Competency"
          name="competencyId"
          hint={
            ownCompetency && !ownCompetency.active
              ? 'The current competency is inactive. You can keep it, but once you choose another, you cannot choose it again.'
              : undefined
          }
          value={values.competencyId}
          onChange={(event) => onChange({ competencyId: event.target.value })}
          error={errors.competencyId}
          disabled={!competencies.data}
        >
          <option value="">{competencies.data ? 'Choose a competency' : 'Loading competencies…'}</option>
          {ownCompetency && competencies.data && (
            <option value={ownCompetency.id}>
              {ownCompetency.name} ({CATEGORY_LABELS[ownCompetency.category]}
              {ownCompetency.active ? '' : ', inactive'})
            </option>
          )}
          {loadedCompetencies.map((competency) => (
            <option key={competency.id} value={competency.id}>
              {competency.name} ({CATEGORY_LABELS[competency.category]})
            </option>
          ))}
        </SelectField>
      )}
      {competencies.data?.truncated && <p className={styles.muted}>Only the first 100 active competencies are listed.</p>}
      <SelectField
        label="Question type"
        name="type"
        value={values.type}
        onChange={(event) => onChange({ type: event.target.value as QuestionType | '' })}
        error={errors.type}
      >
        <option value="">Choose a question type</option>
        {QUESTION_TYPES.map((type) => (
          <option key={type} value={type}>
            {TYPE_LABELS[type]}
          </option>
        ))}
      </SelectField>
      <SelectField
        label="Difficulty"
        name="difficulty"
        value={values.difficulty}
        onChange={(event) => onChange({ difficulty: event.target.value as QuestionDifficulty | '' })}
        error={errors.difficulty}
      >
        <option value="">Choose a difficulty</option>
        {DIFFICULTIES.map((difficulty) => (
          <option key={difficulty} value={difficulty}>
            {DIFFICULTY_LABELS[difficulty]}
          </option>
        ))}
      </SelectField>
      <FormField
        label="Estimated duration (minutes)"
        name="estimatedDurationMinutes"
        type="number"
        min={DURATION_MIN}
        max={DURATION_MAX}
        step={1}
        inputMode="numeric"
        hint={`From ${DURATION_MIN} to ${DURATION_MAX} minutes.`}
        value={values.estimatedDurationMinutes}
        onChange={(event) => onChange({ estimatedDurationMinutes: event.target.value })}
        error={errors.estimatedDurationMinutes}
      />
      {levels.status === 'error' ? (
        <ErrorState error={levels.error} onRetry={levels.reload} />
      ) : !levels.data ? (
        <p className={styles.muted}>Loading seniority levels…</p>
      ) : (
        <CheckboxGroupField
          label="Seniority levels"
          name="seniorityLevelIds"
          hint="The levels the question suits. Choose at least one."
          options={levelOptions}
          selected={values.seniorityLevelIds}
          onChange={(seniorityLevelIds) => onChange({ seniorityLevelIds })}
          error={errors.seniorityLevelIds}
        />
      )}
      {levels.data?.truncated && <p className={styles.muted}>Only the first 100 active seniority levels are listed.</p>}
      <TextAreaField
        label="Tags (optional)"
        name="tags"
        rows={2}
        hint={`At most ${MAX_TAGS}, separated by commas or spaces, for example java-memory-model, gc. Letters and digits with single hyphens between words; saved in lowercase.`}
        value={values.tags}
        onChange={(event) => onChange({ tags: event.target.value })}
        error={errors.tags}
      />
    </>
  )
}
