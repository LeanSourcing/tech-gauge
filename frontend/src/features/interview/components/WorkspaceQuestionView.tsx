import { memo } from 'react'
import { DIFFICULTY_LABELS, TYPE_LABELS } from '../../../shared/domain/questionMetadata'
import styles from '../../../shared/styles/pages.module.css'
import interviewStyles from '../interview.module.css'
import { questionAnchor, type WorkspaceQuestion } from '../types'

/**
 * One question of the workspace with its full content (I46): text, expected answer, the rubric for the scores 1 to 5,
 * practical scenario and follow-ups. The rubric and the practical scenario are collapsed until the interviewer opens
 * them, as they take much space (developer's requests, 2026-12-23); native `details`, so the keyboard and screen
 * readers can open them. Without a practical scenario, one line says so. `number` is its place in the interview. Memoized: the
 * workspace renders again on every change of the draft, the questions never change (review of Step 38).
 */
export const WorkspaceQuestionView = memo(function WorkspaceQuestionView({ question, number }: { question: WorkspaceQuestion; number: number }) {
  const minutes = question.allocatedDurationMinutes ?? question.estimatedDurationMinutes
  return (
    <section id={questionAnchor(question)} className={interviewStyles.question} aria-labelledby={`${questionAnchor(question)}-title`}>
      <h3 id={`${questionAnchor(question)}-title`}>
        {number}. {question.title}
      </h3>
      <p className={styles.muted}>
        {TYPE_LABELS[question.type]} · {DIFFICULTY_LABELS[question.difficulty]} · {minutes} minutes
        {question.allocatedDurationMinutes !== null && ` (estimated ${question.estimatedDurationMinutes})`} · version{' '}
        {question.questionVersionNumber}
      </p>
      <h4>Question</h4>
      <p className={styles.multiline}>{question.questionText}</p>
      <h4>Expected answer</h4>
      <p className={styles.multiline}>{question.expectedAnswer}</p>
      <details className={interviewStyles.collapsible}>
        <summary>Rubric (scores 1 to 5)</summary>
        <table>
          <caption className="visually-hidden">Rubric of {question.title}: what an answer looks like at each score</caption>
          <thead>
            <tr>
              <th scope="col">Score</th>
              <th scope="col">Description</th>
            </tr>
          </thead>
          <tbody>
            {/* Always five levels, for the scores 1 to 5: the database requires each one */}
            {question.rubric.map((level, index) => (
              <tr key={index}>
                <th scope="row">{index + 1}</th>
                <td className={styles.multiline}>{level}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </details>
      {question.practicalScenario ? (
        <details className={interviewStyles.collapsible}>
          <summary>Practical scenario</summary>
          <p className={styles.multiline}>{question.practicalScenario}</p>
        </details>
      ) : (
        <p className={styles.muted}>Practical scenario: none.</p>
      )}
      <h4>Follow-up questions</h4>
      {question.followUpQuestions.length > 0 ? (
        <ol>
          {question.followUpQuestions.map((text, index) => (
            <li key={index} className={styles.multiline}>
              {text}
            </li>
          ))}
        </ol>
      ) : (
        <p className={styles.muted}>None.</p>
      )}
    </section>
  )
})
