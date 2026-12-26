import styles from '../../../shared/styles/pages.module.css'
import { markLabel } from '../../evaluation/types'
import type { ReportQuestionScore } from '../types'

/**
 * The question scores of a submitted evaluation in the report: the marked questions, in the interview's order, with
 * their number and title. Unlike HR's own view there are no notes: they never leave the evaluation module (RPT P2).
 */
export function ReportQuestionScores({
  questions,
  caption,
  captionHidden = false,
}: {
  questions: readonly ReportQuestionScore[]
  caption: string
  /** Hides the caption visually; the table keeps its accessible name. */
  captionHidden?: boolean
}) {
  const rows = questions.filter((question) => markLabel(question) !== null)
  if (rows.length === 0) {
    return <p className={styles.muted}>No question scores.</p>
  }
  return (
    <table>
      <caption className={captionHidden ? 'visually-hidden' : undefined}>{caption}</caption>
      <thead>
        <tr>
          <th scope="col">Question</th>
          <th scope="col">Score</th>
        </tr>
      </thead>
      <tbody>
        {rows.map((question) => (
          <tr key={question.questionId}>
            <th scope="row">
              {question.number}. {question.title}
            </th>
            <td>{markLabel(question)}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
