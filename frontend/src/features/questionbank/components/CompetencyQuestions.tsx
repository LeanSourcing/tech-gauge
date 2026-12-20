import { useId } from 'react'
import { Link } from 'react-router'
import { EmptyState } from '../../../shared/components/EmptyState'
import { ErrorState } from '../../../shared/components/ErrorState'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { listQuestions } from '../api'
import { DIFFICULTY_LABELS, STATUS_LABELS, STATUS_TONES, TYPE_LABELS } from '../types'

/**
 * The questions of one competency, in every status, sorted by title: the first page, with a link to the question
 * bank filtered to the competency when there are more. Technical administrators only, like every question endpoint.
 * Give it a `key` per competency: it keeps its data while loading again, as lists do.
 */
export function CompetencyQuestions({ competencyId }: { competencyId: number }) {
  // The query holds filter values as they appear in the address, so the ID is a string
  const questions = useAsync((signal) => listQuestions({ competencyId: String(competencyId), page: 0 }, signal),
    competencyId)
  const heading = useId()
  const page = questions.data
  const filtered = `/questions?competencyId=${competencyId}`

  return (
    <section aria-labelledby={heading}>
      <h2 id={heading}>Questions</h2>
      {questions.status === 'error' && <ErrorState error={questions.error} onRetry={questions.reload} />}
      {!page ? (
        // Plain text, not a live region: the page's own messages are the ones announced
        questions.status === 'loading' && <p className={styles.muted}>Loading questions…</p>
      ) : page.totalElements === 0 ? (
        <EmptyState message="No questions use this competency yet." />
      ) : (
        <>
          <table aria-busy={questions.status === 'loading'}>
            <caption className="visually-hidden">Questions of this competency, {page.totalElements} in total</caption>
            <thead>
              <tr>
                <th scope="col">Title</th>
                <th scope="col">Type</th>
                <th scope="col">Difficulty</th>
                <th scope="col">Seniority levels</th>
                <th scope="col">Status</th>
              </tr>
            </thead>
            <tbody>
              {page.content.map((question) => (
                <tr key={question.id}>
                  <th scope="row">
                    <Link to={`/questions/${question.id}`}>{question.title}</Link>
                  </th>
                  <td>{TYPE_LABELS[question.type]}</td>
                  <td>{DIFFICULTY_LABELS[question.difficulty]}</td>
                  <td>{question.seniorityLevels.map((level) => level.name).join(', ')}</td>
                  <td>
                    <StatusBadge tone={STATUS_TONES[question.status]}>{STATUS_LABELS[question.status]}</StatusBadge>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
          {page.totalElements > page.content.length && (
            <p className={styles.muted}>
              Showing {page.content.length} of {page.totalElements}.{' '}
              <Link to={filtered}>View all {page.totalElements} questions</Link>
            </p>
          )}
        </>
      )}
    </section>
  )
}
