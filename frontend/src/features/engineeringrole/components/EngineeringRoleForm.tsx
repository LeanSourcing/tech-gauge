import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { ErrorState } from '../../../shared/components/ErrorState'
import { FormField, SelectField, TextAreaField } from '../../../shared/components/FormField'
import { useAsync } from '../../../shared/hooks/useAsync'
import styles from '../../../shared/styles/pages.module.css'
import { listSeniorityLevelOptions } from '../api'
import {
  DESCRIPTION_MAX_LENGTH,
  DURATION_MAX,
  DURATION_MIN,
  NAME_MAX_LENGTH,
  type CreateEngineeringRoleRequest,
  type EngineeringRole,
} from '../types'

const FIELDS = ['name', 'description', 'seniorityLevelId', 'defaultDurationMinutes'] as const

interface EngineeringRoleFormProps {
  /** The role being edited; without it, the form creates a new role. */
  role?: EngineeringRole
  submitLabel: string
  onSubmit: (values: CreateEngineeringRoleRequest) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the role first. */
  onReload?: () => void
}

/**
 * Creates or edits a role's own fields; the competencies have their own page. Only active seniority levels can be
 * selected, but a role keeps its current level after that level was deactivated.
 */
export function EngineeringRoleForm({ role, submitLabel, onSubmit, onCancel, onReload }: EngineeringRoleFormProps) {
  const levels = useAsync((signal) => listSeniorityLevelOptions(true, signal), 'active-levels')
  const [name, setName] = useState(role?.name ?? '')
  const [description, setDescription] = useState(role?.description ?? '')
  const [levelId, setLevelId] = useState(role ? String(role.seniorityLevel.id) : '')
  const [duration, setDuration] = useState(role ? String(role.defaultDurationMinutes) : '60')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  const current = role?.seniorityLevel
  const keepsInactiveLevel = current !== undefined && !current.active

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    if (!name.trim()) {
      found.name = 'Enter a name.'
    } else if (name.trim().length > NAME_MAX_LENGTH) {
      found.name = `Use at most ${NAME_MAX_LENGTH} characters.`
    }
    if (description.trim().length > DESCRIPTION_MAX_LENGTH) {
      found.description = `Use at most ${DESCRIPTION_MAX_LENGTH} characters.`
    }
    if (!levelId) {
      found.seniorityLevelId = 'Choose a seniority level.'
    }
    const minutes = Number(duration.trim())
    if (!/^\d+$/.test(duration.trim()) || minutes < DURATION_MIN || minutes > DURATION_MAX) {
      found.defaultDurationMinutes = `Enter a whole number of minutes from ${DURATION_MIN} to ${DURATION_MAX}.`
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
        name: name.trim(),
        description: description.trim() || null,
        seniorityLevelId: Number(levelId),
        defaultDurationMinutes: Number(duration.trim()),
      })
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
        hint="For example Senior Backend Developer. Unique among active roles."
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={errors.name}
      />
      <TextAreaField
        label="Description (optional)"
        name="description"
        value={description}
        onChange={(event) => setDescription(event.target.value)}
        error={errors.description}
      />
      {levels.status === 'error' ? (
        <ErrorState error={levels.error} onRetry={levels.reload} />
      ) : (
        <SelectField
          label="Seniority level"
          name="seniorityLevelId"
          hint={
            keepsInactiveLevel
              ? 'The current level is inactive. You can keep it, but once you choose another level, you cannot choose it again.'
              : undefined
          }
          value={levelId}
          onChange={(event) => setLevelId(event.target.value)}
          error={errors.seniorityLevelId}
          disabled={!levels.data}
        >
          <option value="">{levels.data ? 'Choose a seniority level' : 'Loading seniority levels…'}</option>
          {keepsInactiveLevel && <option value={current.id}>{current.name} (inactive)</option>}
          {levels.data?.items.map((level) => (
            <option key={level.id} value={level.id}>
              {level.name}
            </option>
          ))}
        </SelectField>
      )}
      {levels.data?.truncated && <p className={styles.muted}>Only the first 100 active seniority levels are listed.</p>}
      <FormField
        label="Default interview duration (minutes)"
        name="defaultDurationMinutes"
        type="number"
        min={DURATION_MIN}
        max={DURATION_MAX}
        step={1}
        inputMode="numeric"
        hint={`From ${DURATION_MIN} to ${DURATION_MAX} minutes.`}
        value={duration}
        onChange={(event) => setDuration(event.target.value)}
        error={errors.defaultDurationMinutes}
      />
      <div className={styles.actions}>
        <button type="submit" disabled={submitting}>
          {submitting ? 'Saving…' : submitLabel}
        </button>
        <button type="button" className="secondary" onClick={onCancel} disabled={submitting}>
          Cancel
        </button>
      </div>
    </form>
  )
}
