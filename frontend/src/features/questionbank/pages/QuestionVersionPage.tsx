import { Link } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import styles from '../../../shared/styles/pages.module.css'
import { getQuestion, getQuestionVersion } from '../api'
import { DateTime } from '../../../shared/components/DateTime'
import { QuestionContent } from '../components/QuestionContent'

/** Technical administrators only: the read-only content of one version, current or earlier. */
export function QuestionVersionPage() {
  const id = useIdParam()
  const versionId = useIdParam('versionId')
  const question = useAsync((signal) => getQuestion(id, signal), id)
  const version = useAsync((signal) => getQuestionVersion(id, versionId, signal), `${id}:${versionId}`)
  const content = version.data
  const current = question.data?.currentVersionNumber

  return (
    <>
      <p>
        <Link to={`/questions/${id}/versions`}>All versions</Link>
      </p>
      <h1 tabIndex={-1}>
        {question.data?.title ?? 'Question'}
        {content ? `, version ${content.versionNumber}` : ''}
      </h1>
      {/* When the question does not exist, the version fails too; one message is enough */}
      {question.status === 'error' && version.status !== 'error' && (
        <ErrorState error={question.error} onRetry={question.reload} />
      )}
      {version.status === 'error' && <ErrorState error={version.error} onRetry={version.reload} />}
      {!content ? (
        version.status !== 'error' && <LoadingState label="Loading the version" />
      ) : (
        <>
          <p>
            Created <DateTime value={content.createdAt} />.{' '}
            {current === undefined ? null : content.versionNumber === current ? (
              'This is the current version.'
            ) : (
              <span className={styles.muted}>
                This is an earlier version; the current version is {current}. It is kept unchanged for the interviews
                that used it.
              </span>
            )}
          </p>
          <QuestionContent content={content} />
        </>
      )}
    </>
  )
}
