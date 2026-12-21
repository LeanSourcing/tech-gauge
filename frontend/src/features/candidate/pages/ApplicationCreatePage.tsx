import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { addApplication, getCandidate } from '../api'
import { ApplicationForm } from '../components/ApplicationForm'

/**
 * HR only. The candidate is loaded for its version and its open applications; the form is keyed by the version, so
 * loading the latest version after a conflict starts it again.
 */
export function ApplicationCreatePage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const candidate = useAsync((signal) => getCandidate(id, signal), id)
  const details = `/candidates/${id}`
  const current = candidate.data

  return (
    <>
      <p>
        <Link to={details}>Back to the candidate</Link>
      </p>
      <h1 tabIndex={-1}>{current ? `New application of ${current.fullName}` : 'New application'}</h1>
      {candidate.status === 'error' && <ErrorState error={candidate.error} onRetry={candidate.reload} />}
      {!current ? (
        candidate.status !== 'error' && <LoadingState label="Loading the candidate" />
      ) : (
        <ApplicationForm
          key={current.version}
          candidate={current}
          submitLabel="Add application"
          onSubmit={async (values) => {
            await addApplication(id, { ...values, version: current.version })
            navigate(details, { state: { notice: 'The application has been added.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={candidate.reload}
        />
      )}
    </>
  )
}
