import { useEffect, useRef, useState, type FormEvent } from 'react'
import { Link, useNavigate } from 'react-router'
import { ApiError, errorMessage, fieldErrors } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ErrorState } from '../../../shared/components/ErrorState'
import { RadioGroupField, TextAreaField } from '../../../shared/components/FormField'
import { LoadingState } from '../../../shared/components/LoadingState'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useIdParam } from '../../../shared/hooks/useIdParam'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import styles from '../../../shared/styles/pages.module.css'
import { ProvisionalNotice, ResultsSummary } from '../../evaluation/components/ResultsViews'
import { FormFrame } from '../../interview/components/FormFrame'
import { getReport, recordHiringDecision } from '../api'
import {
  DECISION_REASON_MAX_LENGTH,
  decisionErrors,
  HIRING_DECISION_LABELS,
  HIRING_DECISIONS,
  NOT_FOUND_FOR_HIRING_MANAGER as NOT_FOUND,
  type HiringDecisionChoice,
  type InterviewReport,
} from '../types'

/**
 * A hiring manager records the final hiring decision of a completed interview (RPT H8): Hire or Do not hire, with the
 * reason, next to a summary of the results. The decision is final, so it is confirmed before it is sent; then the
 * report shows it. The backend decides who may record it (`canRecordDecision`) and checks everything again.
 */
export function RecordDecisionPage() {
  const id = useIdParam()
  const loaded = useAsync((signal) => getReport(id, signal), id)
  const report = loaded.status !== 'error' && loaded.data?.interviewId === id ? loaded.data : undefined
  const failure = loaded.status === 'error' && loaded.error instanceof ApiError ? loaded.error.status : null
  const reportPath = `/reports/${id}`

  return (
    <>
      <p>
        <Link to={reportPath}>Back to the report</Link>
      </p>
      <h1 tabIndex={-1}>Record hiring decision</h1>
      {failure === 404 ? (
        <p role="alert" className={styles.error}>
          {NOT_FOUND}
        </p>
      ) : failure === 409 ? (
        <p role="alert">The report is available once the interview is completed.</p>
      ) : (
        loaded.status === 'error' && <ErrorState error={loaded.error} onRetry={loaded.reload} />
      )}
      {!report ? (
        loaded.status !== 'error' && <LoadingState label="Loading the report" />
      ) : report.hiringDecision ? (
        <p>
          A hiring decision has already been recorded for this interview. <Link to={reportPath}>View the decision</Link>
        </p>
      ) : !report.canRecordDecision ? (
        // A user with HR and hiring manager who is not one of this interview's hiring managers
        <p role="alert">Only the interview's hiring managers can record its hiring decision.</p>
      ) : (
        <DecisionForm report={report} onGone={loaded.reload} />
      )}
    </>
  )
}

interface DecisionFormProps {
  report: InterviewReport
  /** Loads the report again after the backend no longer finds it for this user, so that the page says so. */
  onGone: () => void
}

function DecisionForm({ report, onGone }: DecisionFormProps) {
  const navigate = useNavigate()
  const [decision, setDecision] = useState('')
  const [reason, setReason] = useState('')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [decidedMeanwhile, setDecidedMeanwhile] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [errorsShown, setErrorsShown] = useState(0)
  const form = useRef<HTMLFormElement | null>(null)
  const changed = decision !== '' || reason !== ''
  useUnsavedChangesWarning(changed && !submitting)
  const reportPath = `/reports/${report.interviewId}`
  const submitted = report.evaluations.length

  // After a failed check or a backend 400, the first invalid field takes the focus, so that its error is read
  useEffect(() => {
    if (errorsShown > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    }
  }, [errorsShown])

  function showErrors(found: Record<string, string>) {
    setErrors(found)
    if (Object.keys(found).length > 0) {
      setErrorsShown((count) => count + 1)
    }
  }

  /** The checks first; the decision is final, so it is confirmed before it is sent. */
  function review(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    form.current = event.currentTarget
    const found = decisionErrors(decision, reason)
    showErrors(found)
    setFormError(null)
    setDecidedMeanwhile(false)
    if (Object.keys(found).length === 0) {
      setConfirming(true)
    }
  }

  async function record() {
    setSubmitting(true)
    try {
      await recordHiringDecision(report.interviewId, { decision: decision as HiringDecisionChoice, reason })
      navigate(reportPath, { state: { notice: 'The hiring decision has been recorded.' } })
    } catch (error) {
      setConfirming(false)
      setSubmitting(false)
      const { byField, other } = fieldErrors(error, ['decision', 'reason'])
      showErrors(byField)
      const status = error instanceof ApiError ? error.status : null
      setFormError(status === 404 ? NOT_FOUND : (other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error))))
      if (status === 404 || status === 403) {
        // The interview is no longer this user's: the page shows why, without a form that cannot be sent
        onGone()
      } else if (status === 409) {
        // The backend's 409 names the reason; the way to the decision is offered only once there is one. What was
        // typed stays either way.
        const latest = await getReport(report.interviewId).catch(() => null)
        setDecidedMeanwhile(latest?.hiringDecision != null)
      }
    }
  }

  return (
    <FormFrame
      onSubmit={review}
      submitLabel="Record decision"
      submitting={submitting}
      changed={changed}
      stale={false}
      formError={formError}
      subject="your decision"
      onCancel={() => navigate(reportPath)}
    >
      {decidedMeanwhile && (
        <p>
          <Link to={reportPath}>View the decision</Link>
        </p>
      )}
      <p>
        {report.candidate.fullName}, {report.engineeringRole.name}{' '}
        <span className={styles.muted}>({report.engineeringRole.seniorityLevel})</span>, {report.templateName}
      </p>
      {submitted === 0 ? (
        <p className={styles.muted}>No evaluation was submitted for this interview.</p>
      ) : (
        <>
          {!report.complete && <ProvisionalNotice submitted={submitted} interviewers={report.interviewers.length} />}
          <ResultsSummary results={report} headingLevel={2} />
        </>
      )}
      <p>
        Scores and recommendations inform the decision; you make it. <Link to={reportPath}>Read the full report</Link>
      </p>
      <RadioGroupField
        label="Decision"
        name="decision"
        options={HIRING_DECISIONS}
        value={decision}
        onChange={setDecision}
        error={errors.decision}
      />
      <TextAreaField
        label="Reason"
        name="reason"
        rows={6}
        hint={`At most ${DECISION_REASON_MAX_LENGTH} characters. HR and the interview's hiring managers read it in the report.`}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
        error={errors.reason}
      />
      <ConfirmDialog
        open={confirming}
        title={`Record this decision: ${decision ? HIRING_DECISION_LABELS[decision as HiringDecisionChoice] : ''}?`}
        message="The decision is final: you cannot change it afterwards. HR and the interview's hiring managers will see it."
        confirmLabel="Record decision"
        cancelLabel="Keep editing"
        busy={submitting}
        onConfirm={() => void record()}
        onCancel={() => setConfirming(false)}
      />
    </FormFrame>
  )
}
