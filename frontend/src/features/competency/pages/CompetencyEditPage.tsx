import { useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getCompetency, updateCompetency } from '../api'
import { CompetencyForm } from '../components/CompetencyForm'

/**
 * Technical administrators only. The form is keyed by the version, so loading the latest version after a conflict
 * starts the form again with the new values.
 */
export function CompetencyEditPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const competency = useAsync((signal) => getCompetency(id, signal), id)
  const details = `/competencies/${id}`
  const current = competency.data

  return (
    <>
      <h1 tabIndex={-1}>Edit competency</h1>
      {/* Also when an older version is shown, for example when loading the latest version failed */}
      {competency.status === 'error' && <ErrorState error={competency.error} onRetry={competency.reload} />}
      {!current ? (
        competency.status !== 'error' && <LoadingState label="Loading the competency" />
      ) : (
        <CompetencyForm
          key={current.version}
          competency={current}
          submitLabel="Save"
          onSubmit={async (values) => {
            await updateCompetency(id, { ...values, version: current.version })
            navigate(details, { state: { notice: 'The competency has been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={competency.reload}
        />
      )}
    </>
  )
}
