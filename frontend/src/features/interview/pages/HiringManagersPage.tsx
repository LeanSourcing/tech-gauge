import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { getInterview, listHiringManagerOptions, replaceHiringManagers } from '../api'
import { FormFrame } from '../components/FormFrame'
import { UserPicker } from '../components/UserPicker'
import { useInterviewForm } from '../components/useInterviewForm'
import { canChangeHiringManagers, hiringManagerErrors, MAX_HIRING_MANAGERS, type Interview } from '../types'

/**
 * HR only: the hiring managers of an interview, who read its report once it is completed (RPT P4, R5). Saved as a
 * complete list, in any status but cancelled; the list may be empty. The form is keyed by the version, so loading
 * the latest version starts it again.
 */
export function HiringManagersPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getInterview(id, signal), id)
  const interview = loaded.data?.id === id ? loaded.data : undefined

  return (
    <>
      <p>
        <Link to={`/interviews/${id}`}>Back to the interview</Link>
      </p>
      <h1 tabIndex={-1}>Change hiring managers</h1>
      {loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />}
      {!interview ? (
        loaded.status !== 'error' && <LoadingState label="Loading the interview" />
      ) : !canChangeHiringManagers(interview.status) ? (
        <p>The hiring managers of a cancelled interview cannot be changed.</p>
      ) : (
        <HiringManagersForm key={interview.version} interview={interview} onReload={loaded.reload} />
      )}
    </>
  )
}

function HiringManagersForm({ interview, onReload }: { interview: Interview; onReload: () => void }) {
  const navigate = useNavigate()
  const options = useAsync((signal) => listHiringManagerOptions(signal), 'hiring-manager-options')
  const [initial] = useState(() => interview.hiringManagers.map((manager) => String(manager.id)))
  const [selected, setSelected] = useState(initial)
  const changed = JSON.stringify([...selected].sort()) !== JSON.stringify([...initial].sort())
  const form = useInterviewForm(changed)
  const details = `/interviews/${interview.id}`

  async function send() {
    await replaceHiringManagers(interview.id, { hiringManagerIds: selected.map(Number), version: interview.version })
    navigate(details, { state: { notice: 'The hiring managers have been saved.' } })
  }

  return (
    <FormFrame
      onSubmit={form.submit(() => hiringManagerErrors(selected), send)}
      submitLabel="Save"
      submitting={form.submitting}
      submitDisabled={!options.data}
      changed={changed}
      stale={form.stale}
      formError={form.formError}
      subject="the hiring managers"
      onCancel={() => navigate(details)}
      onReload={onReload}
    >
      <p>
        {interview.candidate.fullName}, {interview.templateName}
      </p>
      <p>Hiring managers read the interview's report once it is completed, with the interviewers' feedback.</p>
      <UserPicker
        options={options}
        assigned={interview.hiringManagers}
        selected={selected}
        onChange={setSelected}
        error={form.errors.hiringManagerIds}
        label="Hiring managers"
        name="hiringManagerIds"
        hint={`At most ${MAX_HIRING_MANAGERS}, or none. ${selected.length} chosen.`}
        loadingSubject="the hiring managers"
        noUsersMessage="No users have the hiring manager role yet. A technical administrator can give it to users."
      />
    </FormFrame>
  )
}
