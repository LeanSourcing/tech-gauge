import styles from '../../../shared/styles/pages.module.css'
import { RUBRIC_SCORES, type QuestionVersion } from '../types'

/** The read-only content of one version: question, expected answer, rubric, practical scenario and follow-ups. */
export function QuestionContent({ content }: { content: QuestionVersion }) {
  return (
    <>
      <h2>Question</h2>
      <p className={styles.multiline}>{content.questionText}</p>
      <h2>Expected answer</h2>
      <p className={styles.multiline}>{content.expectedAnswer}</p>
      <h2>Rubric</h2>
      <table>
        <caption className="visually-hidden">What an answer looks like at each score</caption>
        <thead>
          <tr>
            <th scope="col">Score</th>
            <th scope="col">Description</th>
          </tr>
        </thead>
        <tbody>
          {RUBRIC_SCORES.map((score, index) => (
            <tr key={score}>
              <th scope="row">{index + 1}</th>
              <td className={styles.multiline}>{content.rubric[score]}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <h2>Practical scenario</h2>
      {content.practicalScenario ? (
        <p className={styles.multiline}>{content.practicalScenario}</p>
      ) : (
        <p className={styles.muted}>No practical scenario.</p>
      )}
      <h2>Follow-up questions</h2>
      {content.followUpQuestions.length > 0 ? (
        <ol>
          {content.followUpQuestions.map((text, index) => (
            <li key={index} className={styles.multiline}>
              {text}
            </li>
          ))}
        </ol>
      ) : (
        <p className={styles.muted}>No follow-up questions.</p>
      )}
    </>
  )
}
