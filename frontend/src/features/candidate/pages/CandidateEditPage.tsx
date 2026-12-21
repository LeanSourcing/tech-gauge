import { useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getCandidate, updateCandidate } from '../api'
import { CandidateForm } from '../components/CandidateForm'

/**
 * HR only: the candidate's own fields. The form is keyed by the version, so loading the latest version after a
 * conflict starts it again with the new values.
 */
export function CandidateEditPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const candidate = useAsync((signal) => getCandidate(id, signal), id)
  const details = `/candidates/${id}`
  const current = candidate.data

  return (
    <>
      <h1 tabIndex={-1}>Edit candidate</h1>
      {/* Also when an older version is shown, for example when loading the latest version failed */}
      {candidate.status === 'error' && <ErrorState error={candidate.error} onRetry={candidate.reload} />}
      {!current ? (
        candidate.status !== 'error' && <LoadingState label="Loading the candidate" />
      ) : (
        <CandidateForm
          key={current.version}
          candidate={current}
          submitLabel="Save"
          onSubmit={async (values) => {
            await updateCandidate(id, { ...values, version: current.version })
            navigate(details, { state: { notice: 'The candidate has been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={candidate.reload}
        />
      )}
    </>
  )
}
