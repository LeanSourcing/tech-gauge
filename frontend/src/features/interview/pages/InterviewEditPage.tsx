import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getInterview, updateInterview } from '../api'
import { FormFrame } from '../components/FormFrame'
import { TimeFields } from '../components/TimeFields'
import { useInterviewForm } from '../components/useInterviewForm'
import { isEditable, timeErrors, timeToSend, toLocalInput, type Interview } from '../types'

/**
 * HR only: the time and duration of a draft or scheduled interview. The template cannot change: the interview keeps
 * its copy (I3). The form is keyed by the version, so loading the latest version starts it again.
 */
export function InterviewEditPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getInterview(id, signal), id)
  const interview = loaded.data?.id === id ? loaded.data : undefined

  return (
    <>
      <p>
        <Link to={`/interviews/${id}`}>Back to the interview</Link>
      </p>
      <h1 tabIndex={-1}>Edit time</h1>
      {loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />}
      {!interview ? (
        loaded.status !== 'error' && <LoadingState label="Loading the interview" />
      ) : !isEditable(interview.status) ? (
        <p>Only draft and scheduled interviews can be changed.</p>
      ) : (
        <EditForm key={interview.version} interview={interview} onReload={loaded.reload} />
      )}
    </>
  )
}

function EditForm({ interview, onReload }: { interview: Interview; onReload: () => void }) {
  const navigate = useNavigate()
  const [initial] = useState(() => ({ time: toLocalInput(interview.scheduledAt), duration: String(interview.durationMinutes) }))
  const [values, setValues] = useState(initial)
  const changed = JSON.stringify(values) !== JSON.stringify(initial)
  const form = useInterviewForm(changed)
  const details = `/interviews/${interview.id}`
  const scheduled = interview.status === 'SCHEDULED'

  async function send() {
    await updateInterview(interview.id, {
      scheduledAt: timeToSend(values, interview.scheduledAt),
      durationMinutes: Number(values.duration),
      version: interview.version,
    })
    navigate(details, { state: { notice: 'The time and duration have been saved.' } })
  }

  return (
    <FormFrame
      onSubmit={form.submit(() => timeErrors(values, interview.scheduledAt, scheduled), send)}
      submitLabel="Save"
      submitting={form.submitting}
      changed={changed}
      stale={form.stale}
      formError={form.formError}
      subject="the interview"
      onCancel={() => navigate(details)}
      onReload={onReload}
    >
      <p>
        {interview.candidate.fullName}, {interview.templateName}
      </p>
      <TimeFields values={values} onChange={(changes) => setValues((previous) => ({ ...previous, ...changes }))} errors={form.errors} timeRequired={scheduled} />
    </FormFrame>
  )
}
