import { RadioGroupField, TextAreaField } from '../../../shared/components/FormField'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { LIMITS, SCORES, scoreLabel, type Score } from '../types'
import { useEvaluation } from './useEvaluation'

const SCORE_OPTIONS = [{ value: '', label: 'No score yet' }, ...SCORES.map((score) => ({ value: String(score), label: scoreLabel(score) }))]

/**
 * The interviewer's score and evidence for one competency, at the end of its step, after its questions and their
 * rubrics (W1): editable in a draft, read-only once submitted, absent before the evaluation starts.
 */
export function CompetencyScore({ competencyId, name }: { competencyId: number; name: string }) {
  const { state } = useEvaluation()
  const headingId = `score-${competencyId}`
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
          <dd>{score?.score ? scoreLabel(score.score as Score) : '–'}</dd>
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
      <RadioGroupField
        label={`Score for ${name}`}
        hint="The rubrics of the questions above describe each level."
        name={`score-${competencyId}`}
        options={SCORE_OPTIONS}
        value={score.score === null ? '' : String(score.score)}
        onChange={(value) => update({ score: value === '' ? null : Number(value) })}
        error={form.errors[`scores.${competencyId}.score`]}
      />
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
