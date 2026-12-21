import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { FormField, SelectField, TextAreaField } from '../../../shared/components/FormField'
import { useAsync } from '../../../shared/hooks/useAsync'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import styles from '../../../shared/styles/pages.module.css'
import { listEngineeringRoleOptions } from '../api'
import {
  DESCRIPTION_MAX_LENGTH,
  DURATION_MAX,
  DURATION_MIN,
  NAME_MAX_LENGTH,
  type CreateInterviewTemplateRequest,
  type InterviewTemplate,
  type UpdateInterviewTemplateRequest,
} from '../types'

const FIELDS = ['name', 'description', 'engineeringRoleId', 'durationMinutes'] as const

interface CommonProps {
  submitLabel: string
  onCancel: () => void
  /** Loads the latest version after someone else saved the template first. */
  onReload?: () => void
}

/** Without a template, the form creates one and may leave the duration empty; editing always sends a duration. */
type InterviewTemplateFormProps = CommonProps &
  (
    | { template?: undefined; onSubmit: (values: CreateInterviewTemplateRequest) => Promise<void> }
    | { template: InterviewTemplate; onSubmit: (values: Omit<UpdateInterviewTemplateRequest, 'version'>) => Promise<void> }
  )

/**
 * Creates or edits a template's own fields; competencies and questions have their own editors. Only active roles can
 * be chosen, but a template keeps its current role after that role was deactivated. A new template may leave the
 * duration empty to use the role's default. The form warns before its changes are lost (FRN-04 Q3).
 */
export function InterviewTemplateForm(props: InterviewTemplateFormProps) {
  const { template, submitLabel, onCancel, onReload } = props
  const roles = useAsync((signal) => listEngineeringRoleOptions(true, signal), 'active-roles')
  const [initial] = useState(() => ({
    name: template?.name ?? '',
    description: template?.description ?? '',
    roleId: template ? String(template.engineeringRole.id) : '',
    duration: template ? String(template.durationMinutes) : '',
  }))
  const [values, setValues] = useState(initial)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)

  const changed = JSON.stringify(values) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)

  const current = template?.engineeringRole
  const keepsInactiveRole = current !== undefined && !current.active
  const chosenRole = roles.data?.items.find((role) => String(role.id) === values.roleId)

  function set(changes: Partial<typeof values>) {
    setValues((previous) => ({ ...previous, ...changes }))
  }

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    const name = values.name.trim()
    if (!name) {
      found.name = 'Enter a name.'
    } else if (name.length > NAME_MAX_LENGTH) {
      found.name = `Use at most ${NAME_MAX_LENGTH} characters.`
    }
    if (values.description.trim().length > DESCRIPTION_MAX_LENGTH) {
      found.description = `Use at most ${DESCRIPTION_MAX_LENGTH} characters.`
    }
    if (!values.roleId) {
      found.engineeringRoleId = 'Choose an engineering role.'
    }
    const duration = values.duration.trim()
    const minutes = Number(duration)
    if (duration === '' ? template !== undefined : !/^\d+$/.test(duration) || minutes < DURATION_MIN || minutes > DURATION_MAX) {
      found.durationMinutes = `Enter a whole number of minutes from ${DURATION_MIN} to ${DURATION_MAX}.`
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
      const fields = {
        name: values.name.trim(),
        description: values.description.trim() || null,
        engineeringRoleId: Number(values.roleId),
      }
      const duration = values.duration.trim()
      if (props.template) {
        await props.onSubmit({ ...fields, durationMinutes: Number(duration) })
      } else {
        await props.onSubmit({ ...fields, durationMinutes: duration === '' ? null : Number(duration) })
      }
    } catch (error) {
      if (isStaleVersion(error)) {
        setStale(true)
      } else {
        const { byField, other } = fieldErrors(error, FIELDS)
        setErrors(byField)
        setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
      }
    } finally {
      setSubmitting(false)
    }
  }

  const roleHints = [
    template && "Changing the role keeps the template's competencies and questions as they are.",
    keepsInactiveRole && 'The current role is inactive. You can keep it, but once you save the template with another role, you cannot choose it again.',
  ].filter(Boolean)

  return (
    <form noValidate onSubmit={handleSubmit} className={styles.form}>
      {stale && onReload && <ConflictMessage onReload={onReload} />}
      {formError && (
        <p role="alert" className={styles.error}>
          {formError}
        </p>
      )}
      <FormField
        label="Name"
        name="name"
        hint="For example Technical Screening. Unique among templates that are not archived."
        value={values.name}
        onChange={(event) => set({ name: event.target.value })}
        error={errors.name}
      />
      <TextAreaField
        label="Description (optional)"
        name="description"
        value={values.description}
        onChange={(event) => set({ description: event.target.value })}
        error={errors.description}
      />
      {roles.status === 'error' ? (
        <ErrorState error={roles.error} onRetry={roles.reload} />
      ) : (
        <SelectField
          label="Engineering role"
          name="engineeringRoleId"
          hint={roleHints.length > 0 ? roleHints.join(' ') : "The template's seniority level is the role's."}
          value={values.roleId}
          onChange={(event) => set({ roleId: event.target.value })}
          error={errors.engineeringRoleId}
          disabled={!roles.data}
        >
          <option value="">{roles.data ? 'Choose an engineering role' : 'Loading engineering roles…'}</option>
          {keepsInactiveRole && <option value={current.id}>{current.name} (inactive)</option>}
          {roles.data?.items.map((role) => (
            <option key={role.id} value={role.id}>
              {role.name} ({role.seniorityLevelName})
            </option>
          ))}
        </SelectField>
      )}
      {roles.data?.truncated && <p className={styles.muted}>Only the first 100 active engineering roles are listed.</p>}
      <FormField
        label={template ? 'Interview duration (minutes)' : 'Interview duration (minutes, optional)'}
        name="durationMinutes"
        type="number"
        min={DURATION_MIN}
        max={DURATION_MAX}
        step={1}
        inputMode="numeric"
        hint={
          template
            ? `From ${DURATION_MIN} to ${DURATION_MAX} minutes.`
            : `From ${DURATION_MIN} to ${DURATION_MAX} minutes. Leave empty to use the role's default${
                chosenRole ? ` (${chosenRole.defaultDurationMinutes} minutes)` : ''
              }.`
        }
        value={values.duration}
        onChange={(event) => set({ duration: event.target.value })}
        error={errors.durationMinutes}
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
        message="Your changes to this template have not been saved."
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
