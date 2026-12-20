import { useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getEngineeringRole, updateEngineeringRole } from '../api'
import { EngineeringRoleForm } from '../components/EngineeringRoleForm'

/**
 * Technical administrators only. The form is keyed by the version, so loading the latest version after a conflict
 * starts the form again with the new values.
 */
export function EngineeringRoleEditPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const role = useAsync((signal) => getEngineeringRole(id, signal), id)
  const details = `/engineering-roles/${id}`
  const current = role.data

  return (
    <>
      <h1 tabIndex={-1}>Edit engineering role</h1>
      {/* Also when an older version is shown, for example when loading the latest version failed */}
      {role.status === 'error' && <ErrorState error={role.error} onRetry={role.reload} />}
      {!current ? (
        role.status !== 'error' && <LoadingState label="Loading the engineering role" />
      ) : (
        <EngineeringRoleForm
          key={current.version}
          role={current}
          submitLabel="Save"
          onSubmit={async (values) => {
            await updateEngineeringRole(id, { ...values, version: current.version })
            navigate(details, { state: { notice: 'The engineering role has been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={role.reload}
        />
      )}
    </>
  )
}
