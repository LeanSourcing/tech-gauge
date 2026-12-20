import { useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getEngineeringRole, replaceRoleCompetencies } from '../api'
import { RoleCompetencyEditor } from '../components/RoleCompetencyEditor'

/**
 * Technical administrators only. The editor is keyed by the version, so loading the latest version after a conflict
 * starts it again with the saved set.
 */
export function RoleCompetenciesPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const role = useAsync((signal) => getEngineeringRole(id, signal), id)
  const details = `/engineering-roles/${id}`
  const current = role.data

  return (
    <>
      <h1 tabIndex={-1}>{current ? `Competencies of ${current.name}` : 'Competencies of the role'}</h1>
      {role.status === 'error' && <ErrorState error={role.error} onRetry={role.reload} />}
      {!current ? (
        role.status !== 'error' && <LoadingState label="Loading the engineering role" />
      ) : (
        <RoleCompetencyEditor
          key={current.version}
          role={current}
          onSubmit={async (competencies) => {
            await replaceRoleCompetencies(id, { competencies, version: current.version })
            navigate(details, { state: { notice: 'The competencies have been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={role.reload}
        />
      )}
    </>
  )
}
