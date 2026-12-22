import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getInterview, listInterviewerOptions, replaceInterviewers } from '../api'
import { FormFrame } from '../components/FormFrame'
import { InterviewerPicker } from '../components/InterviewerPicker'
import { useInterviewForm } from '../components/useInterviewForm'
import { interviewerErrors, isEditable, type Interview } from '../types'

/**
 * HR only: the interviewers of a draft or scheduled interview, saved as a complete list. The form is keyed by the
 * version, so loading the latest version starts it again.
 */
export function InterviewersPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getInterview(id, signal), id)
  const interview = loaded.data?.id === id ? loaded.data : undefined

  return (
    <>
      <p>
        <Link to={`/interviews/${id}`}>Back to the interview</Link>
      </p>
      <h1 tabIndex={-1}>Change interviewers</h1>
      {loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />}
      {!interview ? (
        loaded.status !== 'error' && <LoadingState label="Loading the interview" />
      ) : !isEditable(interview.status) ? (
        <p>Only draft and scheduled interviews can be changed.</p>
      ) : (
        <InterviewersForm key={interview.version} interview={interview} onReload={loaded.reload} />
      )}
    </>
  )
}

function InterviewersForm({ interview, onReload }: { interview: Interview; onReload: () => void }) {
  const navigate = useNavigate()
  const options = useAsync((signal) => listInterviewerOptions(signal), 'interviewer-options')
  const [initial] = useState(() => interview.interviewers.map((interviewer) => String(interviewer.id)))
  const [selected, setSelected] = useState(initial)
  const changed = JSON.stringify([...selected].sort()) !== JSON.stringify([...initial].sort())
  const form = useInterviewForm(changed)
  const details = `/interviews/${interview.id}`
  const scheduled = interview.status === 'SCHEDULED'

  async function send() {
    await replaceInterviewers(interview.id, { interviewerIds: selected.map(Number), version: interview.version })
    navigate(details, { state: { notice: 'The interviewers have been saved.' } })
  }

  return (
    <FormFrame
      onSubmit={form.submit(() => interviewerErrors(selected, scheduled), send)}
      submitLabel="Save"
      submitting={form.submitting}
      submitDisabled={!options.data}
      changed={changed}
      stale={form.stale}
      formError={form.formError}
      subject="the interviewers"
      onCancel={() => navigate(details)}
      onReload={onReload}
    >
      <p>
        {interview.candidate.fullName}, {interview.templateName}
      </p>
      <InterviewerPicker
        options={options}
        assigned={interview.interviewers}
        selected={selected}
        onChange={setSelected}
        error={form.errors.interviewerIds}
        required={scheduled}
      />
    </FormFrame>
  )
}
