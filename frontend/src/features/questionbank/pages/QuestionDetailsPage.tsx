import { Link } from 'react-router'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { StatusFeedback } from '../../../shared/components/StatusFeedback'
import { StatusBadge } from '../../../shared/components/StatusBadge'
import { CATEGORY_LABELS } from '../../../shared/domain/competencyCategory'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useStatusChange } from '../../../shared/hooks/useStatusChange'
import styles from '../../../shared/styles/pages.module.css'
import { changeQuestionStatus, getQuestion } from '../api'
import { DateTime } from '../../../shared/components/DateTime'
import { QuestionContent } from '../components/QuestionContent'
import { DIFFICULTY_LABELS, STATUS_ACTIONS, STATUS_LABELS, STATUS_TONES, TYPE_LABELS, type QuestionStatus } from '../types'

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

/** Technical administrators only: the question with its current content, including the expected answer and rubric. */
export function QuestionDetailsPage() {
  const id = useIdParam()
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
            <dd>
              <StatusBadge tone={STATUS_TONES[data.status]}>{STATUS_LABELS[data.status]}</StatusBadge>
            </dd>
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
              <>
                <Link to="edit" className="secondary">
                  Edit details
                </Link>
                <Link to="versions/new" className="secondary">
                  New version
                </Link>
              </>
            )}
            <Link to="versions" className="secondary">
              Version history
            </Link>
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
          <QuestionContent content={content} />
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
