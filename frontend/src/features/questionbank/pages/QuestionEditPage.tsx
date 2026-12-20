import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getQuestion, updateQuestion } from '../api'
import { QuestionForm } from '../components/QuestionForm'

/**
 * Technical administrators only: the metadata, which is not versioned. The form is keyed by the version, so loading
 * the latest version after a conflict starts it again with the new values. Archived questions are read-only.
 */
export function QuestionEditPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const question = useAsync((signal) => getQuestion(id, signal), id)
  const details = `/questions/${id}`
  const current = question.data

  return (
    <>
      <h1 tabIndex={-1}>Edit question details</h1>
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
            The question text, expected answer, rubric and follow-up questions are versioned; they are not changed here.
          </p>
          <QuestionForm
            key={current.version}
            parts="metadata"
            question={current}
            submitLabel="Save"
            onSubmit={async (values) => {
              await updateQuestion(id, { ...values, version: current.version })
              navigate(details, { state: { notice: 'The question details have been saved.' } })
            }}
            onCancel={() => navigate(details)}
            onReload={question.reload}
          />
        </>
      )}
    </>
  )
}
