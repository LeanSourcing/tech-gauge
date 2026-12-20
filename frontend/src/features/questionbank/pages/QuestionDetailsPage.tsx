import { Link, useParams } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { formatDateTime } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { changeQuestionStatus, getQuestion } from '../api'
import { DIFFICULTY_LABELS, RUBRIC_SCORES, STATUS_ACTIONS, STATUS_LABELS, TYPE_LABELS, type QuestionStatus } from '../types'

const INACTIVE = (
  <>
    {' '}
    <span className={styles.muted}>(inactive)</span>
  </>
)

/** No transition leads back to DRAFT. Only active questions can be selected for templates (QBK D4). */
function statusNotice(target: QuestionStatus): string {
  return target === 'ARCHIVED' ? 'The question has been archived.' : 'The question is now active and can be used in interview templates.'
}

function DateTime({ value }: { value: string }) {
  return <time dateTime={value}>{formatDateTime(value)}</time>
}

/** Technical administrators only: the question with its current content, including the expected answer and rubric. */
export function QuestionDetailsPage() {
  const id = useParams().id ?? ''
  const loaded = useAsync((signal) => getQuestion(id, signal), id)
  const status = useStatusChange(
    id,
    loaded,
    (target: QuestionStatus, version) => changeQuestionStatus(id, { status: target, version }),
    statusNotice,
  )
  const { data } = status
  const content = data?.currentVersion

  return (
    <>
      <p>
        <Link to="/questions">All questions</Link>
      </p>
      <h1 tabIndex={-1}>{data ? data.title : 'Question'}</h1>
      <StatusFeedback notice={status.notice} error={status.error} onReload={status.reload} />
      {status.loadError !== null && <ErrorState error={status.loadError} onRetry={status.reload} />}
      {!data || !content ? (
        status.loadError === null && <LoadingState label="Loading the question" />
      ) : (
        <>
          <dl className={styles.details} aria-busy={status.loading}>
            <dt>Status</dt>
            <dd>{STATUS_LABELS[data.status]}</dd>
            <dt>Competency</dt>
            <dd>
              {data.competency.name} ({CATEGORY_LABELS[data.competency.category]})
              {!data.competency.active && INACTIVE}
            </dd>
            <dt>Type</dt>
            <dd>{TYPE_LABELS[data.type]}</dd>
            <dt>Difficulty</dt>
            <dd>{DIFFICULTY_LABELS[data.difficulty]}</dd>
            <dt>Estimated duration</dt>
            <dd>{data.estimatedDurationMinutes} minutes</dd>
            <dt>Seniority levels</dt>
            <dd>
              {data.seniorityLevels.map((level, index) => (
                <span key={level.id}>
                  {index > 0 && ', '}
                  {level.name}
                  {!level.active && INACTIVE}
                </span>
              ))}
            </dd>
            <dt>Tags</dt>
            <dd>{data.tags.length > 0 ? data.tags.join(', ') : <span className={styles.muted}>No tags</span>}</dd>
            <dt>Current version</dt>
            <dd>
              Version {data.currentVersionNumber}, created <DateTime value={content.createdAt} />
            </dd>
            <dt>Created</dt>
            <dd>
              <DateTime value={data.createdAt} />
            </dd>
            <dt>Last changed</dt>
            <dd>
              <DateTime value={data.updatedAt} />
            </dd>
          </dl>
          <div className={styles.actions}>
            {data.status !== 'ARCHIVED' && (
              <Link to="edit" className="secondary">
                Edit details
              </Link>
            )}
            {STATUS_ACTIONS[data.status].map((action) => (
              <button
                key={action.target}
                type="button"
                className="secondary"
                onClick={() => (action.target === 'ARCHIVED' ? status.setConfirming(true) : status.changeStatus(action.target))}
                disabled={status.busy || status.loading}
              >
                {action.label}
              </button>
            ))}
          </div>
          {data.status === 'ARCHIVED' && (
            <p className={styles.muted}>Archived questions cannot be changed. Reactivate the question to change it.</p>
          )}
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
          <ConfirmDialog
            open={status.confirming}
            title="Archive this question?"
            message={`${data.title} can no longer be selected for interview templates or changed. Interviews that already use it keep their copy. You can reactivate it later.`}
            confirmLabel="Archive"
            busy={status.busy}
            onConfirm={() => status.changeStatus('ARCHIVED')}
            onCancel={() => status.setConfirming(false)}
          />
        </>
      )}
    </>
  )
}
