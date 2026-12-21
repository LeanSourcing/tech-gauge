import { useState, type FormEvent } from 'react'
import { ApiError, errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { FormField, TextAreaField } from '../../../shared/components/FormField'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import styles from '../../../shared/styles/pages.module.css'
import {
  EMAIL_MAX_LENGTH,
  EMAIL_PATTERN,
  FULL_NAME_MAX_LENGTH,
  INTERNAL_NOTES_MAX_LENGTH,
  PHONE_MAX_LENGTH,
  PHONE_PATTERN,
  PROFILE_REFERENCE_MAX_LENGTH,
  type Candidate,
  type CreateCandidateRequest,
} from '../types'

const FIELDS = ['fullName', 'email', 'phone', 'profileReference', 'internalNotes'] as const

interface CandidateFormProps {
  /** The candidate to edit; without one, the form creates a candidate. */
  candidate?: Candidate
  submitLabel: string
  onSubmit: (values: CreateCandidateRequest) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the candidate first. */
  onReload?: () => void
}

function tooLong(max: number): string {
  return `Use at most ${max} characters.`
}

/**
 * Creates or edits a candidate's own fields; applications have their own actions. Empty optional fields are sent as
 * null, which clears them. The checks are those of the backend, which checks again; a duplicate email is shown on the
 * email field. The form warns before its changes are lost.
 */
export function CandidateForm({ candidate, submitLabel, onSubmit, onCancel, onReload }: CandidateFormProps) {
  const [initial] = useState(() => ({
    fullName: candidate?.fullName ?? '',
    email: candidate?.email ?? '',
    phone: candidate?.phone ?? '',
    profileReference: candidate?.profileReference ?? '',
    internalNotes: candidate?.internalNotes ?? '',
  }))
  const [values, setValues] = useState(initial)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)

  const changed = JSON.stringify(values) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)

  function set(changes: Partial<typeof values>) {
    setValues((previous) => ({ ...previous, ...changes }))
  }

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    const fullName = values.fullName.trim()
    if (!fullName) {
      found.fullName = 'Enter the full name.'
    } else if (fullName.length > FULL_NAME_MAX_LENGTH) {
      found.fullName = tooLong(FULL_NAME_MAX_LENGTH)
    }
    const email = values.email.trim()
    if (!email) {
      found.email = 'Enter the email address.'
    } else if (email.length > EMAIL_MAX_LENGTH) {
      found.email = tooLong(EMAIL_MAX_LENGTH)
    } else if (!EMAIL_PATTERN.test(email)) {
      found.email = 'Enter an email address such as name@example.com, without spaces or accented letters.'
    }
    const phone = values.phone.trim()
    if (phone.length > PHONE_MAX_LENGTH) {
      found.phone = tooLong(PHONE_MAX_LENGTH)
    } else if (phone && !PHONE_PATTERN.test(phone)) {
      found.phone = 'Use digits, spaces and the characters + ( ) . / - only.'
    }
    if (values.profileReference.trim().length > PROFILE_REFERENCE_MAX_LENGTH) {
      found.profileReference = tooLong(PROFILE_REFERENCE_MAX_LENGTH)
    }
    if (values.internalNotes.trim().length > INTERNAL_NOTES_MAX_LENGTH) {
      found.internalNotes = tooLong(INTERNAL_NOTES_MAX_LENGTH)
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
        fullName: values.fullName.trim(),
        email: values.email.trim(),
        phone: values.phone.trim() || null,
        profileReference: values.profileReference.trim() || null,
        internalNotes: values.internalNotes.trim() || null,
      })
    } catch (error) {
      if (isStaleVersion(error)) {
        setStale(true)
      } else if (error instanceof ApiError && error.status === 409) {
        // The only other conflict of a candidate's own fields: the email belongs to another candidate
        setErrors({ email: errorMessage(error) })
      } else {
        const { byField, other } = fieldErrors(error, FIELDS)
        setErrors(byField)
        setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form noValidate onSubmit={handleSubmit} className={styles.form}>
      {stale && onReload && <ConflictMessage onReload={onReload} />}
      {formError && (
        <p role="alert" className={styles.error}>
          {formError}
        </p>
      )}
      <FormField
        label="Full name"
        name="fullName"
        autoComplete="off"
        value={values.fullName}
        onChange={(event) => set({ fullName: event.target.value })}
        error={errors.fullName}
      />
      <FormField
        label="Email"
        name="email"
        type="email"
        autoComplete="off"
        hint="Each candidate has a different email address. It is stored in lower case."
        value={values.email}
        onChange={(event) => set({ email: event.target.value })}
        error={errors.email}
      />
      <FormField
        label="Phone (optional)"
        name="phone"
        type="tel"
        autoComplete="off"
        hint="Digits, spaces and the characters + ( ) . / -, for example +44 20 7946 0000."
        value={values.phone}
        onChange={(event) => set({ phone: event.target.value })}
        error={errors.phone}
      />
      <FormField
        label="Profile reference (optional)"
        name="profileReference"
        autoComplete="off"
        hint="For example the address of a profile or CV. Addresses starting with http:// or https:// are shown as links."
        value={values.profileReference}
        onChange={(event) => set({ profileReference: event.target.value })}
        error={errors.profileReference}
      />
      <TextAreaField
        label="Internal notes (optional)"
        name="internalNotes"
        value={values.internalNotes}
        onChange={(event) => set({ internalNotes: event.target.value })}
        error={errors.internalNotes}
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
        message="Your changes to this candidate have not been saved."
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
