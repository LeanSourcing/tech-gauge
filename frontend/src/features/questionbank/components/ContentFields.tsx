import { TextAreaField } from '../../../shared/components/FormField'
import fieldStyles from '../../../shared/components/FormField.module.css'
import styles from '../../../shared/styles/pages.module.css'
import {
  EXPECTED_ANSWER_MAX_LENGTH,
  PRACTICAL_SCENARIO_MAX_LENGTH,
  QUESTION_TEXT_MAX_LENGTH,
  RUBRIC_LEVEL_MAX_LENGTH,
  RUBRIC_SCORES,
} from '../types'
import { FollowUpList } from './FollowUpList'
import type { ContentValues, FormErrors } from './questionValues'

const SCORE_LABELS = ['Score 1 (lowest)', 'Score 2', 'Score 3', 'Score 4', 'Score 5 (highest)']

interface ContentFieldsProps {
  values: ContentValues
  errors: FormErrors
  onChange: (changes: Partial<ContentValues>) => void
}

/** The versioned content of a question: used for a new question and, in Step 12, for a new version. */
export function ContentFields({ values, errors, onChange }: ContentFieldsProps) {
  return (
    <>
      <TextAreaField
        label="Question text"
        name="questionText"
        rows={6}
        hint={`What the interviewer asks. Up to ${QUESTION_TEXT_MAX_LENGTH} characters.`}
        value={values.questionText}
        onChange={(event) => onChange({ questionText: event.target.value })}
        error={errors.questionText}
      />
      <TextAreaField
        label="Expected answer"
        name="expectedAnswer"
        rows={8}
        hint={`For interviewers only. Up to ${EXPECTED_ANSWER_MAX_LENGTH} characters.`}
        value={values.expectedAnswer}
        onChange={(event) => onChange({ expectedAnswer: event.target.value })}
        error={errors.expectedAnswer}
      />
      <fieldset className={fieldStyles.group}>
        <legend>
          <h3>Rubric</h3>
        </legend>
        <p className={styles.muted}>
          What an answer looks like at each score of the 1-5 scale. All five are required, each up to {RUBRIC_LEVEL_MAX_LENGTH}{' '}
          characters.
        </p>
        {RUBRIC_SCORES.map((score, index) => (
          <TextAreaField
            key={score}
            label={SCORE_LABELS[index]}
            name={`rubric.${score}`}
            rows={2}
            value={values.rubric[score]}
            onChange={(event) => onChange({ rubric: { ...values.rubric, [score]: event.target.value } })}
            error={errors[`rubric.${score}`]}
          />
        ))}
      </fieldset>
      <TextAreaField
        label="Practical scenario (optional)"
        name="practicalScenario"
        rows={4}
        hint={`A situation to discuss, up to ${PRACTICAL_SCENARIO_MAX_LENGTH} characters.`}
        value={values.practicalScenario}
        onChange={(event) => onChange({ practicalScenario: event.target.value })}
        error={errors.practicalScenario}
      />
      <FollowUpList items={values.followUps} errors={errors} onChange={(followUps) => onChange({ followUps })} />
    </>
  )
}
