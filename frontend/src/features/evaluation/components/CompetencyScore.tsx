import { RadioGroupField, TextAreaField } from '../../../shared/components/FormField'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { competencyScoreLabel, LIMITS, SCORES, scoreLabel, type EvaluatedQuestion, type QuestionMarkDraft } from '../types'
import { useEvaluation } from './useEvaluation'

/**
 * The marks of the competency's questions, as a reminder next to its score (R5): "2. Garbage collection: 4". The
 * backend calculates the score from them (D3).
 */
function MarksReminder({ questions, marks }: { questions: readonly EvaluatedQuestion[]; marks: readonly QuestionMarkDraft[] }) {
  const marked = questions.flatMap((question) => {
    const mark = marks.find((item) => item.questionId === question.questionId)
    return mark && (mark.notAsked || mark.score !== null) ? [`${question.number}. ${question.title}: ${mark.notAsked ? 'not asked' : mark.score}`] : []
  })
  if (marked.length === 0) {
    return null
  }
  return <p className={styles.muted}>Your question marks: {marked.join(' · ')}.</p>
}

const SCORE_OPTIONS = [{ value: '', label: 'No score yet' }, ...SCORES.map((score) => ({ value: String(score), label: scoreLabel(score) }))]

/**
 * The interviewer's score and evidence for one competency, at the end of its step, after its questions and their
 * rubrics (W1): editable in a draft, read-only once submitted, absent before the evaluation starts.
 */
export function CompetencyScore({ competencyId, name }: { competencyId: number; name: string }) {
  const { state, questions, competencies } = useEvaluation()
  const calculated = competencies.find((competency) => competency.competencyId === competencyId)?.calculated ?? false
  const headingId = `score-${competencyId}`
  const own = questions.filter((question) => question.competencyId === competencyId)
  if (state.kind === 'waiting' || state.kind === 'notStarted') {
    return (
      <p className={styles.muted}>
        {state.kind === 'waiting'
          ? 'You can score this competency once HR starts the interview.'
          : 'Start your evaluation in the overview to score this competency.'}
      </p>
    )
  }
  if (state.kind === 'submitted') {
    const score = state.evaluation.scores.find((item) => item.competencyId === competencyId)
    return (
      <section aria-labelledby={headingId} className={evaluationStyles.score}>
        <h3 id={headingId}>Your score for {name}</h3>
        <dl className={styles.details}>
          <dt>Score</dt>
          <dd>{score?.score ? competencyScoreLabel(score.score, calculated) : '–'}</dd>
          <dt>Evidence</dt>
          <dd className={styles.multiline}>{score?.evidence ?? <span className={styles.muted}>None</span>}</dd>
        </dl>
      </section>
    )
  }
  if (state.kind !== 'draft') {
    return null
  }
  const { form } = state
  const score = form.draft.scores.find((item) => item.competencyId === competencyId)
  if (!score) {
    return null
  }
  function update(change: Partial<{ score: number | null; evidence: string }>) {
    form.change((current) => ({
      ...current,
      scores: current.scores.map((item) => (item.competencyId === competencyId ? { ...item, ...change } : item)),
    }))
  }
  return (
    <section aria-labelledby={headingId} className={evaluationStyles.score}>
      <h3 id={headingId}>Your score for {name}</h3>
      <MarksReminder questions={own} marks={form.draft.questions} />
      {score.calculated ? (
        // Calculated by the backend on every save (D3): the value as last saved
        <p>
          Score, the mean of your question scores when your draft was last saved:{' '}
          <strong>{score.score === null ? 'none yet' : competencyScoreLabel(score.score, true)}</strong>
        </p>
      ) : (
        <RadioGroupField
          label={`Score for ${name}`}
          hint="This competency has no questions in the interview: score it yourself."
          name={`score-${competencyId}`}
          options={SCORE_OPTIONS}
          value={score.score === null ? '' : String(score.score)}
          onChange={(value) => update({ score: value === '' ? null : Number(value) })}
          error={form.errors[`scores.${competencyId}.score`]}
        />
      )}
      <TextAreaField
        label={`Evidence for ${name}`}
        hint={`What the candidate said or did. Up to ${LIMITS.evidence} characters.`}
        value={score.evidence}
        maxLength={LIMITS.evidence}
        onChange={(event) => update({ evidence: event.target.value })}
        error={form.errors[`scores.${competencyId}.evidence`]}
      />
    </section>
  )
}
