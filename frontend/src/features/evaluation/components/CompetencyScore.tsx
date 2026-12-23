import { RadioGroupField, TextAreaField } from '../../../shared/components/FormField'
import { LiveStatus } from '../../../shared/components/LiveStatus'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { competencyScoreLabel, LIMITS, SCORES, scoreLabel, type EvaluatedQuestion, type QuestionMarkDraft } from '../types'
import { useEvaluation } from './useEvaluation'

/**
 * The scores of the competency's questions as the draft has them, as a reminder next to its score (R5): "2. Garbage
 * collection: 4". The backend calculates the score from them when the draft is saved (D3).
 */
function MarksReminder({ questions, marks }: { questions: readonly EvaluatedQuestion[]; marks: readonly QuestionMarkDraft[] }) {
  const marked = questions.flatMap((question) => {
    const mark = marks.find((item) => item.questionId === question.questionId)
    return mark && (mark.notAsked || mark.score !== null) ? [`${question.number}. ${question.title}: ${mark.notAsked ? 'not asked' : mark.score}`] : []
  })
  if (marked.length === 0) {
    return null
  }
  return <p className={styles.muted}>Your question scores: {marked.join(' · ')}.</p>
}

/**
 * A calculated score as the backend saved it, with how many questions it comes from (K3), and a note while the
 * question scores have changed since (K4). Nothing is calculated here: the draft is saved on every change of step.
 */
function CalculatedScore({
  score,
  questions,
  saved,
  draft,
}: {
  score: number | null
  questions: readonly EvaluatedQuestion[]
  saved: readonly { questionId: number; score: number | null }[]
  draft: readonly QuestionMarkDraft[]
}) {
  const scoreOf = (marks: readonly { questionId: number; score: number | null }[], questionId: number) =>
    marks.find((mark) => mark.questionId === questionId)?.score ?? null
  const scored = questions.filter((question) => scoreOf(saved, question.questionId) !== null).length
  const changed = questions.some((question) => scoreOf(saved, question.questionId) !== scoreOf(draft, question.questionId))
  return (
    <>
      <p>
        {score === null ? (
          <>
            Score: <strong>none yet</strong>. It is the mean of the scored questions above.
          </>
        ) : (
          <>
            Score: <strong>{competencyScoreLabel(score, true)}</strong>, the mean of {scored === 1 ? '1 scored question' : `${scored} scored questions`}.
          </>
        )}
      </p>
      {/* Announced, so that a screen reader user who scores a question hears that the score shown is outdated */}
      <LiveStatus
        className={styles.muted}
        message={
          changed
            ? 'Your question scores changed: the score is calculated again when your draft is saved (on the next step or with Save draft).'
            : null
        }
      />
    </>
  )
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
        <CalculatedScore
          score={score.score}
          questions={own}
          saved={form.saved.questions}
          draft={form.draft.questions}
        />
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
