import { useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getSeniorityLevel, updateSeniorityLevel } from '../api'
import { SeniorityLevelForm, type SeniorityLevelValues } from '../components/SeniorityLevelForm'

/**
 * Technical administrators only. The form is keyed by the version, so loading the latest version after a conflict
 * starts the form again with the new values.
 */
export function SeniorityLevelEditPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const level = useAsync((signal) => getSeniorityLevel(id, signal), id)
  const details = `/seniority-levels/${id}`
  const current = level.data

  return (
    <>
      <h1 tabIndex={-1}>Edit seniority level</h1>
      {/* Also when an older version is shown, for example when loading the latest version failed */}
      {level.status === 'error' && <ErrorState error={level.error} onRetry={level.reload} />}
      {!current ? (
        level.status !== 'error' && <LoadingState label="Loading the seniority level" />
      ) : (
        <SeniorityLevelForm
          key={current.version}
          level={current}
          submitLabel="Save"
          onSubmit={async ({ name, description, displayOrder }: SeniorityLevelValues) => {
            await updateSeniorityLevel(id, { name, description, displayOrder, version: current.version })
            navigate(details, { state: { notice: 'The seniority level has been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={level.reload}
        />
      )}
    </>
  )
}
