import { Fragment, type ReactNode } from 'react'
import styles from '../../../shared/styles/pages.module.css'
import evaluationStyles from '../evaluation.module.css'
import { formatScore, RECOMMENDATION_LABELS, type EvaluatedCompetency, type EvaluationScore, type Recommendation } from '../types'

interface EvaluationContentProps {
  /** The interview's competencies, in its order; the scores are looked up by competency. */
  competencies: readonly Pick<EvaluatedCompetency, 'competencyId' | 'name'>[]
  scores: readonly EvaluationScore[]
  caption: string
  /** Hides the table's caption when a heading already names the evaluation. */
  captionHidden?: boolean
  /** Listed with the texts when given; HR's view shows it with the summary instead. */
  recommendation?: Recommendation | null
  generalFeedback: string | null
  strengths: string | null
  weaknesses: string | null
  /** Shown between the competency table and the written texts, such as the question scores. */
  beforeTexts?: ReactNode
}

/**
 * The content of a submitted evaluation, read-only: the score and evidence per competency, then the texts. Shown to the
 * interviewer after the submission (Step 36) and to HR for every submitted evaluation (Step 37).
 */
export function EvaluationContent({ competencies, scores, caption, captionHidden = false, recommendation, generalFeedback, strengths, weaknesses, beforeTexts }: EvaluationContentProps) {
  const byCompetency = new Map(scores.map((score) => [score.competencyId, score]))
  const entries: [string, string | null][] = [
    ...(recommendation !== undefined ? [['Recommendation', recommendation ? RECOMMENDATION_LABELS[recommendation] : null] as [string, string | null]] : []),
    ['General feedback', generalFeedback],
    ['Strengths', strengths],
    ['Weaknesses', weaknesses],
  ]
  return (
    <>
      <table>
        <caption className={captionHidden ? 'visually-hidden' : undefined}>{caption}</caption>
        <thead>
          <tr>
            <th scope="col">Competency</th>
            <th scope="col">Score</th>
            <th scope="col">Evidence</th>
          </tr>
        </thead>
        <tbody>
          {competencies.map((competency) => {
            const score = byCompetency.get(competency.competencyId)
            return (
              <tr key={competency.competencyId}>
                <th scope="row">{competency.name}</th>
                {/* Every score with two decimals, as calculated scores have them, whether calculated or not (K7, K8) */}
                <td>{score?.score != null ? formatScore(score.score) : '–'}</td>
                <td className={styles.multiline}>{score?.evidence ?? <span className={styles.muted}>None</span>}</td>
              </tr>
            )
          })}
        </tbody>
      </table>
      {beforeTexts && <div className={evaluationStyles.beforeTexts}>{beforeTexts}</div>}
      <dl className={styles.details}>
        {entries.map(([label, value]) => (
          <Fragment key={label}>
            <dt>{label}</dt>
            <dd className={styles.multiline}>{value ?? <span className={styles.muted}>None</span>}</dd>
          </Fragment>
        ))}
      </dl>
    </>
  )
}
