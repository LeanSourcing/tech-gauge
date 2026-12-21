import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { FormField, SelectField } from '../../../shared/components/FormField'
import { formatDate } from '../../../shared/format/date'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import styles from '../../../shared/styles/pages.module.css'
import { listEngineeringRoleOptions } from '../api'
import {
  EARLIEST_APPLIED_ON,
  INACTIVE_SUFFIX,
  isOpen,
  RECRUITMENT_REFERENCE_MAX_LENGTH,
  today,
  type AddApplicationRequest,
  type Candidate,
  type CandidateApplication,
} from '../types'

const FIELDS = ['engineeringRoleId', 'recruitmentReference', 'appliedOn'] as const

const DATE = /^\d{4}-\d{2}-\d{2}$/

interface ApplicationFormProps {
  candidate: Candidate
  /** The application to edit; without one, the form adds an application. */
  application?: CandidateApplication
  submitLabel: string
  onSubmit: (values: Omit<AddApplicationRequest, 'version'>) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else changed the candidate first. */
  onReload: () => void
}

/**
 * Adds or edits an application. New applications choose an active role for which the candidate has no open
 * application; the role of an application can change only while it is new, and it keeps an inactive role. The date
 * is the browser's today when adding, and always sent, so that the date saved is the one shown. The backend checks
 * everything again. The form warns before its changes are lost.
 */
export function ApplicationForm({ candidate, application, submitLabel, onSubmit, onCancel, onReload }: ApplicationFormProps) {
  const roles = useAsync((signal) => listEngineeringRoleOptions(true, signal), 'active-roles')
  const [initial] = useState(() => ({
    roleId: application ? String(application.engineeringRole.id) : '',
    reference: application?.recruitmentReference ?? '',
    appliedOn: application?.appliedOn ?? today(),
  }))
  const [values, setValues] = useState(initial)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)

  const changed = JSON.stringify(values) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)

  const current = application?.engineeringRole
  const roleLocked = application !== undefined && application.status !== 'NEW'
  const keepsInactiveRole = current !== undefined && !current.active
  /** Roles with another open application of the candidate; the backend refuses a second one. */
  const taken = new Set(
    candidate.applications
      .filter((other) => other.id !== application?.id && isOpen(other.status))
      .map((other) => other.engineeringRole.id),
  )
  // An application dated after the browser's today (the API allows the server's today plus a day) keeps its date
  const latest = initial.appliedOn > today() ? initial.appliedOn : today()
  // The current role is listed on its own when it cannot be chosen from the active roles, or is not among them
  const separateCurrent =
    current !== undefined && (keepsInactiveRole || roleLocked || roles.data?.items.some((role) => role.id === current.id) === false)

  function set(changes: Partial<typeof values>) {
    setValues((previous) => ({ ...previous, ...changes }))
  }

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    if (!values.roleId) {
      found.engineeringRoleId = 'Choose an engineering role.'
    }
    if (values.reference.trim().length > RECRUITMENT_REFERENCE_MAX_LENGTH) {
      found.recruitmentReference = `Use at most ${RECRUITMENT_REFERENCE_MAX_LENGTH} characters.`
    }
    if (!DATE.test(values.appliedOn)) {
      found.appliedOn = 'Enter the date of the application.'
    } else if (values.appliedOn < EARLIEST_APPLIED_ON || values.appliedOn > latest) {
      found.appliedOn = `Enter a date from ${formatDate(EARLIEST_APPLIED_ON)} to today.`
    }
    return found
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const found = validate()
    setErrors(found)
    setFormError(null)
    setStale(false)
    if (Object.keys(found).length > 0) {
      return
    }
    setSubmitting(true)
    try {
      await onSubmit({
        engineeringRoleId: Number(values.roleId),
        recruitmentReference: values.reference.trim() || null,
        appliedOn: values.appliedOn,
      })
    } catch (error) {
      if (isStaleVersion(error)) {
        setStale(true)
      } else {
        // Conflicts name the rule that was broken, such as a second open application for the role
        const { byField, other } = fieldErrors(error, FIELDS)
        setErrors(byField)
        setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
      }
    } finally {
      setSubmitting(false)
    }
  }

  const roleHint = roleLocked
    ? 'The role can change only while the application is new.'
    : keepsInactiveRole
      ? 'The current role is inactive. You can keep it, but once you save another role, you cannot choose it again.'
      : 'Active roles only. A role with an open application of this candidate cannot be chosen again.'

  return (
    <form noValidate onSubmit={handleSubmit} className={styles.form}>
      {stale && <ConflictMessage onReload={onReload} />}
      {formError && (
        <p role="alert" className={styles.error}>
          {formError}
        </p>
      )}
      {roles.status === 'error' ? (
        <ErrorState error={roles.error} onRetry={roles.reload} />
      ) : (
        <SelectField
          label="Engineering role"
          name="engineeringRoleId"
          hint={roleHint}
          value={values.roleId}
          onChange={(event) => set({ roleId: event.target.value })}
          error={errors.engineeringRoleId}
          disabled={!roles.data || roleLocked}
        >
          <option value="">{roles.data ? 'Choose an engineering role' : 'Loading engineering roles…'}</option>
          {current && separateCurrent && (
            <option value={current.id}>
              {current.name}
              {keepsInactiveRole && INACTIVE_SUFFIX}
            </option>
          )}
          {roles.data?.items
            .filter((role) => !(separateCurrent && role.id === current?.id))
            .map((role) => (
              <option key={role.id} value={role.id} disabled={taken.has(role.id)}>
                {role.name}
                {taken.has(role.id) && ' (open application)'}
              </option>
            ))}
        </SelectField>
      )}
      {roles.data?.truncated && <p className={styles.muted}>Only the first 100 active engineering roles are listed.</p>}
      <FormField
        label="Recruitment reference (optional)"
        name="recruitmentReference"
        autoComplete="off"
        hint="For example the number of the job opening."
        value={values.reference}
        onChange={(event) => set({ reference: event.target.value })}
        error={errors.recruitmentReference}
      />
      <FormField
        label="Applied on"
        name="appliedOn"
        type="date"
        min={EARLIEST_APPLIED_ON}
        max={latest}
        value={values.appliedOn}
        onChange={(event) => set({ appliedOn: event.target.value })}
        error={errors.appliedOn}
      />
      <div className={styles.actions}>
        <button type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : submitLabel}
        </button>
        <button type="button" className="secondary" onClick={() => (changed ? setDiscarding(true) : onCancel())} disabled={submitting}>
          Cancel
        </button>
      </div>
      <ConfirmDialog
        open={discarding}
        title="Discard your changes?"
        message="Your changes to this application have not been saved."
        confirmLabel="Discard changes"
        onConfirm={() => {
          setDiscarding(false)
          onCancel()
        }}
        onCancel={() => setDiscarding(false)}
      />
    </form>
  )
}
