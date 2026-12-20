import { useNavigate } from 'react-router'
import { createQuestion } from '../api'
import { QuestionForm } from '../components/QuestionForm'
import type { CreateQuestionRequest } from '../types'

/** Technical administrators only. New questions are drafts with content version 1. */
export function QuestionCreatePage() {
  const navigate = useNavigate()

  async function create(values: CreateQuestionRequest) {
    const created = await createQuestion(values)
    navigate(`/questions/${created.id}`, {
      state: { notice: 'The question has been created as a draft, version 1. Activate it to use it in interview templates.' },
    })
  }

  return (
    <>
      <h1 tabIndex={-1}>New question</h1>
      <p>The question starts as a draft.</p>
      <QuestionForm parts="all" submitLabel="Create" onSubmit={create} onCancel={() => navigate('/questions')} />
    </>
  )
}
