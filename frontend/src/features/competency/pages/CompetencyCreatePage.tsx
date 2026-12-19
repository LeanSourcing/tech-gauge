import { useNavigate } from 'react-router'
import { createCompetency } from '../api'
import { CompetencyForm } from '../components/CompetencyForm'
import type { CreateCompetencyRequest } from '../types'

/** Technical administrators only. */
export function CompetencyCreatePage() {
  const navigate = useNavigate()

  async function create(values: CreateCompetencyRequest) {
    const created = await createCompetency(values)
    navigate(`/competencies/${created.id}`, { state: { notice: 'The competency has been created.' } })
  }

  return (
    <>
      <h1 tabIndex={-1}>New competency</h1>
      <CompetencyForm submitLabel="Create" onSubmit={create} onCancel={() => navigate('/competencies')} />
    </>
  )
}
