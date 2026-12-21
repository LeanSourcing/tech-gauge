import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getInterviewTemplate, replaceTemplateQuestions } from '../api'
import { TemplateQuestionEditor } from '../components/TemplateQuestionEditor'

/**
 * Technical administrators only. The editor is keyed by the version, so loading the latest version after a conflict
 * starts it again with the saved questions. Archived templates are read-only.
 */
export function TemplateQuestionsPage() {
  const id = useIdParam()
  const navigate = useNavigate()
  const template = useAsync((signal) => getInterviewTemplate(id, signal), id)
  const details = `/interview-templates/${id}`
  const current = template.data

  return (
    <>
      <h1 tabIndex={-1}>{current ? `Questions of ${current.name}` : 'Questions of the interview template'}</h1>
      {/* Also when an older version is shown, for example when loading the latest version failed */}
      {template.status === 'error' && <ErrorState error={template.error} onRetry={template.reload} />}
      {!current ? (
        template.status !== 'error' && <LoadingState label="Loading the interview template" />
      ) : current.status === 'ARCHIVED' ? (
        <p>
          {current.name} is archived and cannot be changed. <Link to={details}>Back to the template</Link>
        </p>
      ) : (
        <TemplateQuestionEditor
          key={current.version}
          template={current}
          onSubmit={async (questions) => {
            await replaceTemplateQuestions(id, { questions, version: current.version })
            navigate(details, { state: { notice: 'The questions have been saved.' } })
          }}
          onCancel={() => navigate(details)}
          onReload={template.reload}
        />
      )}
    </>
  )
}
