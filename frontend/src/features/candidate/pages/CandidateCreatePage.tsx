import { useNavigate } from 'react-router'
import { createCandidate } from '../api'
import { CandidateForm } from '../components/CandidateForm'
import type { CreateCandidateRequest } from '../types'

/** HR only. Applications are added on the candidate's page. */
export function CandidateCreatePage() {
  const navigate = useNavigate()

  async function create(values: CreateCandidateRequest) {
    const created = await createCandidate(values)
    navigate(`/candidates/${created.id}`, { state: { notice: 'The candidate has been created.' } })
  }

  return (
    <>
      <h1 tabIndex={-1}>New candidate</h1>
      <CandidateForm submitLabel="Create" onSubmit={create} onCancel={() => navigate('/candidates')} />
    </>
  )
}
