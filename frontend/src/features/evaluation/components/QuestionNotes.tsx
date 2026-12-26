import styles from '../../../shared/styles/pages.module.css'
import { markLabel, type QuestionAssessment } from '../types'

interface QuestionNotesProps {
  /** The interview's questions in its order, numbered; the marks are looked up by question. */
  questions: readonly { questionId: number; number: number; title: string }[]
  marks: readonly QuestionAssessment[]
  caption: string
  /** Hides the caption visually; the table keeps its accessible name. */
  captionHidden?: boolean
}

/**
 * The question scores of a submitted evaluation (R7, K9): only the marked questions, in the interview's order. Their
 * scores gave the competency scores (D1). HR's view and the interviewer's own summary after the submission.
 */
export function QuestionNotes({ questions, marks, caption, captionHidden }: QuestionNotesProps) {
  const byQuestion = new Map(marks.map((mark) => [mark.questionId, mark]))
  const rows = questions.flatMap((question) => {
    const mark = byQuestion.get(question.questionId)
    return mark && (markLabel(mark) !== null || mark.note !== null) ? [{ question, mark }] : []
  })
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
          <th scope="col">Note</th>
        </tr>
      </thead>
      <tbody>
        {rows.map(({ question, mark }) => (
          <tr key={question.questionId}>
            <th scope="row">
              {question.number}. {question.title}
            </th>
            <td>{markLabel(mark) ?? '–'}</td>
            <td className={styles.multiline}>{mark.note ?? '–'}</td>
          </tr>
        ))}
      </tbody>
    </table>
  )
}
