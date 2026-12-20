import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { createQuestionVersion, getQuestion } from '../api'
import { QuestionForm } from '../components/QuestionForm'

/**
 * Technical administrators only: a new content version, starting from the current content. The form is keyed by the
 * question's version, so loading the latest version after a conflict starts it again from the new current content.
 */
export function QuestionVersionCreatePage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const question = useAsync((signal) => getQuestion(id, signal), id)
  const details = `/questions/${id}`
  const current = question.data

  return (
    <>
      <h1 tabIndex={-1}>New version{current ? ` of ${current.title}` : ''}</h1>
      {question.status === 'error' && <ErrorState error={question.error} onRetry={question.reload} />}
      {!current ? (
        question.status !== 'error' && <LoadingState label="Loading the question" />
      ) : current.status === 'ARCHIVED' ? (
        <p>
          {current.title} is archived and cannot be changed. <Link to={details}>Back to the question</Link>
        </p>
      ) : (
        <>
          <p>
            The form starts from version {current.currentVersionNumber}. Saving creates version {current.currentVersionNumber + 1}{' '}
            and makes it current. Earlier versions stay unchanged, and interviews that were already created keep the version
            they used.
          </p>
          <QuestionForm
            key={current.version}
            parts="content"
            question={current}
            submitLabel={`Save as version ${current.currentVersionNumber + 1}`}
            onSubmit={async (content) => {
              const saved = await createQuestionVersion(id, { content, version: current.version })
              navigate(details, {
                state: { notice: `Version ${saved.currentVersionNumber} has been saved and is now the current version.` },
              })
            }}
            onCancel={() => navigate(details)}
            onReload={question.reload}
          />
        </>
      )}
    </>
  )
}
