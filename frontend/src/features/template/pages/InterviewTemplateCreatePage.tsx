import { useNavigate } from 'react-router'
import { createInterviewTemplate } from '../api'
import { InterviewTemplateForm } from '../components/InterviewTemplateForm'
import type { CreateInterviewTemplateRequest } from '../types'

/** Technical administrators only. New templates are drafts with the competencies of their role. */
export function InterviewTemplateCreatePage() {
  const navigate = useNavigate()

  async function create(values: CreateInterviewTemplateRequest) {
    const created = await createInterviewTemplate(values)
    navigate(`/interview-templates/${created.id}`, {
      state: {
        notice: `The template has been created as a draft with the competencies of ${created.engineeringRole.name}. Add questions to activate it.`,
      },
    })
  }

  return (
    <>
      <h1 tabIndex={-1}>New interview template</h1>
      <p>The template starts as a draft, with the competencies and weights of its engineering role.</p>
      <InterviewTemplateForm submitLabel="Create" onSubmit={create} onCancel={() => navigate('/interview-templates')} />
    </>
  )
}
