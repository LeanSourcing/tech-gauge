import { useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { ErrorState } from '../../../shared/components/ErrorState'
import { SelectField } from '../../../shared/components/FormField'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import styles from '../../../shared/styles/pages.module.css'
import { createInterview, getCandidateForInterview, listInterviewerOptions, listTemplateOptions } from '../api'
import { FormFrame } from '../components/FormFrame'
import { InterviewerPicker } from '../components/InterviewerPicker'
import { TimeFields } from '../components/TimeFields'
import { useInterviewForm } from '../components/useInterviewForm'
import {
  interviewerErrors,
  MAX_DURATION_MINUTES,
  MIN_DURATION_MINUTES,
  SCHEDULABLE_APPLICATION_STATUSES,
  timeErrors,
  timeToSend,
  type CandidateForInterview,
} from '../types'

/**
 * HR only: a new interview for one of the candidate's applications, which must be new or in process. It is created as
 * a draft and opens its details, where Schedule finalises it. The page loads the candidate itself: features never
 * import each other.
 */
export function InterviewCreatePage() {
  const id = useIdParam()
  const applicationId = useIdParam('applicationId')
  const candidate = useAsync((signal) => getCandidateForInterview(id, signal), id)
  // Only the candidate in the address counts, also while another one loads on the same page
  const current = candidate.data?.id === id ? candidate.data : undefined
  const application = current?.applications.find((item) => item.id === applicationId)

  return (
    <>
      <p>
        <Link to={`/candidates/${id}`}>Back to the candidate</Link>
      </p>
      <h1 tabIndex={-1}>Schedule interview</h1>
      {candidate.status === 'error' && <ErrorState error={candidate.error} onRetry={candidate.reload} />}
      {!current ? (
        candidate.status !== 'error' && <LoadingState label="Loading the candidate" />
      ) : !application ? (
        <p role="alert">This application was not found for {current.fullName}.</p>
      ) : (
        <>
          <dl className={styles.details}>
            <dt>Candidate</dt>
            <dd>{current.fullName}</dd>
            <dt>Engineering role</dt>
            <dd>
              {application.engineeringRole.name}
              {!application.engineeringRole.active && <span className={styles.muted}> (inactive)</span>}
            </dd>
          </dl>
          {SCHEDULABLE_APPLICATION_STATUSES.includes(application.status) ? (
            <CreateForm key={application.id} candidate={current} applicationId={application.id} />
          ) : (
            <p>This application is on hold or closed. Interviews are only for applications that are new or in process.</p>
          )}
        </>
      )}
    </>
  )
}

function CreateForm({ candidate, applicationId }: { candidate: CandidateForInterview; applicationId: number }) {
  const navigate = useNavigate()
  const templates = useAsync((signal) => listTemplateOptions(applicationId, signal), applicationId)
  const interviewers = useAsync((signal) => listInterviewerOptions(signal), 'interviewer-options')
  const initial = { templateId: '', time: '', duration: '', interviewerIds: [] as string[] }
  const [values, setValues] = useState(initial)
  // The duration follows the chosen template until it is typed
  const [durationTyped, setDurationTyped] = useState(false)
  const changed = JSON.stringify(values) !== JSON.stringify(initial)
  const form = useInterviewForm(changed)
  const back = `/candidates/${candidate.id}`
  const template = templates.data?.find((item) => String(item.id) === values.templateId)

  function chooseTemplate(templateId: string) {
    const chosen = templates.data?.find((item) => String(item.id) === templateId)
    setValues((previous) => ({
      ...previous,
      templateId,
      duration: durationTyped || !chosen ? previous.duration : String(chosen.durationMinutes),
    }))
  }

  function validate() {
    return {
      ...(values.templateId ? {} : { interviewTemplateId: 'Choose an interview template.' }),
      ...timeErrors(values, null, false),
      ...interviewerErrors(values.interviewerIds, false),
    }
  }

  async function send() {
    const created = await createInterview({
      candidateApplicationId: applicationId,
      interviewTemplateId: Number(values.templateId),
      scheduledAt: timeToSend(values, null),
      durationMinutes: Number(values.duration),
      interviewerIds: values.interviewerIds.map(Number),
    })
    navigate(`/interviews/${created.id}`, {
      state: { notice: 'The interview has been created as a draft. Schedule it once the time and the interviewers are set.' },
    })
  }

  if (templates.status === 'error') {
    return <ErrorState error={templates.error} onRetry={templates.reload} />
  }
  if (!templates.data) {
    return <LoadingState label="Loading the interview templates" />
  }
  if (templates.data.length === 0) {
    return <p>There is no active interview template for this role. A technical administrator must activate one first.</p>
  }
  return (
    <FormFrame
      onSubmit={form.submit(validate, send)}
      submitLabel="Create draft"
      submitting={form.submitting}
      submitDisabled={!interviewers.data}
      changed={changed}
      stale={false}
      formError={form.formError}
      subject="the new interview"
      onCancel={() => navigate(back)}
    >
      <SelectField
        label="Interview template"
        name="interviewTemplateId"
        hint="Active templates for the role. The interview keeps a copy of its competencies and questions."
        value={values.templateId}
        onChange={(event) => chooseTemplate(event.target.value)}
        error={form.errors.interviewTemplateId}
      >
        <option value="">Choose an interview template</option>
        {templates.data.map((item) => (
          <option key={item.id} value={item.id}>
            {item.name} ({item.durationMinutes} minutes)
          </option>
        ))}
      </SelectField>
      <TimeFields
        values={values}
        onChange={(changes) => {
          if (changes.duration !== undefined) {
            setDurationTyped(true)
          }
          setValues((previous) => ({ ...previous, ...changes }))
        }}
        errors={form.errors}
        timeRequired={false}
        durationHint={`From ${MIN_DURATION_MINUTES} to ${MAX_DURATION_MINUTES}; ${template ? `the template plans ${template.durationMinutes}` : 'filled in from the template'}.`}
      />
      <InterviewerPicker
        options={interviewers}
        selected={values.interviewerIds}
        onChange={(interviewerIds) => setValues((previous) => ({ ...previous, interviewerIds }))}
        error={form.errors.interviewerIds}
        required={false}
      />
    </FormFrame>
  )
}
