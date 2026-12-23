import { RadioGroupField, TextAreaField } from '../../../shared/components/FormField'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { LIMITS, markLabel, SCORES, scoreLabel, type EvaluatedQuestion, type QuestionMarkDraft } from '../types'
import { useEvaluation } from './useEvaluation'

const NOT_ASKED = 'not-asked'

/** One choice, so that "Not asked" never comes with a score (R2). */
const MARK_OPTIONS = [
  { value: '', label: 'Not scored yet' },
  { value: NOT_ASKED, label: 'Not asked' },
  ...SCORES.map((score) => ({ value: String(score), label: scoreLabel(score) })),
]

function choiceOf(mark: QuestionMarkDraft): string {
  return mark.notAsked ? NOT_ASKED : mark.score === null ? '' : String(mark.score)
}

/**
 * The interviewer's score of one question, under its rubric (R1, K1): a score against the rubric or "Not asked", and an
 * optional note. The scores of a competency's questions give its score (D1). Editable in a draft, read-only once
 * submitted (K2), absent before the evaluation starts (R6).
 */
export function QuestionMark({ question }: { question: EvaluatedQuestion }) {
  const { state } = useEvaluation()
  const headingId = `mark-${question.questionId}`
  const heading = <h4 id={headingId}>Your score for question {question.number}</h4>
  if (state.kind === 'submitted') {
    const mark = state.evaluation.questions.find((item) => item.questionId === question.questionId)
    const label = mark ? markLabel(mark) : null
    return (
      <section aria-labelledby={headingId} className={evaluationStyles.mark}>
        {heading}
        <dl className={styles.details}>
          <dt>Score</dt>
          <dd>{label ?? <span className={styles.muted}>None</span>}</dd>
          <dt>Note</dt>
          <dd className={styles.multiline}>{mark?.note ?? <span className={styles.muted}>None</span>}</dd>
        </dl>
      </section>
    )
  }
  if (state.kind !== 'draft') {
    return null
  }
  const { form } = state
  const mark = form.draft.questions.find((item) => item.questionId === question.questionId)
  if (!mark) {
    return null
  }
  function update(change: Partial<QuestionMarkDraft>) {
    form.change((current) => ({
      ...current,
      questions: current.questions.map((item) => (item.questionId === question.questionId ? { ...item, ...change } : item)),
    }))
  }
  return (
    <section aria-labelledby={headingId} className={evaluationStyles.mark}>
      {heading}
      <p className={styles.muted}>
        Score it against the rubric above, or choose Not asked. The scores of a competency's questions give its score: their
        mean.
      </p>
      <RadioGroupField
        label={`Score for question ${question.number}`}
        name={`mark-${question.questionId}`}
        options={MARK_OPTIONS}
        value={choiceOf(mark)}
        onChange={(value) =>
          update(value === NOT_ASKED ? { notAsked: true, score: null } : { notAsked: false, score: value === '' ? null : Number(value) })
        }
        error={form.errors[`questions.${question.questionId}.mark`]}
      />
      <TextAreaField
        label={`Note on question ${question.number}`}
        hint={`Up to ${LIMITS.note} characters.`}
        value={mark.note}
        maxLength={LIMITS.note}
        rows={2}
        onChange={(event) => update({ note: event.target.value })}
        error={form.errors[`questions.${question.questionId}.note`]}
      />
    </section>
  )
}
