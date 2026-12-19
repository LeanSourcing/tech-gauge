import { useNavigate } from 'react-router'
import { createEngineeringRole } from '../api'
import { EngineeringRoleForm } from '../components/EngineeringRoleForm'
import type { CreateEngineeringRoleRequest } from '../types'

/** Technical administrators only. New roles start inactive, without competencies. */
export function EngineeringRoleCreatePage() {
  const navigate = useNavigate()

  async function create(values: CreateEngineeringRoleRequest) {
    const created = await createEngineeringRole(values)
    navigate(`/engineering-roles/${created.id}`, {
      state: { notice: 'The engineering role has been created. It is inactive until its competency weights total 100.' },
    })
  }

  return (
    <>
      <h1 tabIndex={-1}>New engineering role</h1>
      <p>The role starts inactive. Add its competencies next.</p>
      <EngineeringRoleForm submitLabel="Create" onSubmit={create} onCancel={() => navigate('/engineering-roles')} />
    </>
  )
}
