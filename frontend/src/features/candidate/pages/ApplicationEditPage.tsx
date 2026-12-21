import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getCandidate, updateApplication } from '../api'
import { ApplicationForm } from '../components/ApplicationForm'
import { isOpen } from '../types'

/**
 * HR only: an open application's role, reference and date. Closed applications are read-only. The form is keyed by
 * the candidate's version, so loading the latest version after a conflict starts it again with the new values.
 */
export function ApplicationEditPage() {
  const id = useIdParam()
  const applicationId = useIdParam('applicationId')
  const navigate = useNavigate()
  const candidate = useAsync((signal) => getCandidate(id, signal), id)
  const details = `/candidates/${id}`
  const current = candidate.data
  const application = current?.applications.find((item) => item.id === applicationId)

  return (
    <>
      <p>
        <Link to={details}>Back to the candidate</Link>
      </p>
      <h1 tabIndex={-1}>Edit application</h1>
      {candidate.status === 'error' && <ErrorState error={candidate.error} onRetry={candidate.reload} />}
      {!current ? (
        candidate.status !== 'error' && <LoadingState label="Loading the candidate" />
      ) : !application ? (
        <p role="alert">This application was not found for {current.fullName}.</p>
      ) : !isOpen(application.status) ? (
        <p>This application is closed and cannot be changed. A new attempt is a new application.</p>
      ) : (
        <ApplicationForm
          key={current.version}
          candidate={current}
          application={application}
          submitLabel="Save"
          onSubmit={async (values) => {
            await updateApplication(id, application.id, { ...values, version: current.version })
            navigate(details, { state: { notice: 'The application has been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={candidate.reload}
        />
      )}
    </>
  )
}
