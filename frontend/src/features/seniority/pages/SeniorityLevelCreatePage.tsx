import { useNavigate } from 'react-router'
import { createSeniorityLevel } from '../api'
import { SeniorityLevelForm, type SeniorityLevelValues } from '../components/SeniorityLevelForm'

/** Technical administrators only. */
export function SeniorityLevelCreatePage() {
  const navigate = useNavigate()

  async function create(values: SeniorityLevelValues) {
    const created = await createSeniorityLevel(values)
    navigate(`/seniority-levels/${created.id}`, { state: { notice: 'The seniority level has been created.' } })
  }

  return (
    <>
      <h1 tabIndex={-1}>New seniority level</h1>
      <SeniorityLevelForm submitLabel="Create" onSubmit={create} onCancel={() => navigate('/seniority-levels')} />
    </>
  )
}
