import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { FormField, TextAreaField } from '../../../shared/components/FormField'
import { CODE_MAX_LENGTH, CODE_PATTERN, DESCRIPTION_MAX_LENGTH, NAME_MAX_LENGTH, type SeniorityLevel } from '../types'
import styles from '../../../shared/styles/pages.module.css'
import formStyles from './SeniorityLevelForm.module.css'

const FIELDS = ['code', 'name', 'description', 'displayOrder'] as const
/** The largest `Integer` the backend accepts. */
const DISPLAY_ORDER_MAX = 2_147_483_647

export interface SeniorityLevelValues {
  code: string
  name: string
  description: string | null
  displayOrder: number
}

interface SeniorityLevelFormProps {
  /** The level being edited; without it, the form creates a new level. */
  level?: SeniorityLevel
  submitLabel: string
  onSubmit: (values: SeniorityLevelValues) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the level first. */
  onReload?: () => void
}

/**
 * Creates or edits a seniority level. Only required fields, lengths, the code pattern and the number are checked
 * here; the backend checks everything and its field errors are shown next to the fields.
 */
export function SeniorityLevelForm({ level, submitLabel, onSubmit, onCancel, onReload }: SeniorityLevelFormProps) {
  const [code, setCode] = useState(level?.code ?? '')
  const [name, setName] = useState(level?.name ?? '')
  const [description, setDescription] = useState(level?.description ?? '')
  const [displayOrder, setDisplayOrder] = useState(level ? String(level.displayOrder) : '')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    if (!level) {
      if (!code) {
        found.code = 'Enter a code.'
      } else if (code.length > CODE_MAX_LENGTH) {
        found.code = `Use at most ${CODE_MAX_LENGTH} characters.`
      } else if (!CODE_PATTERN.test(code)) {
        found.code = 'Start with an uppercase letter and use only uppercase letters, digits and underscores.'
      }
    }
    if (!name.trim()) {
      found.name = 'Enter a name.'
    } else if (name.trim().length > NAME_MAX_LENGTH) {
      found.name = `Use at most ${NAME_MAX_LENGTH} characters.`
    }
    if (description.trim().length > DESCRIPTION_MAX_LENGTH) {
      found.description = `Use at most ${DESCRIPTION_MAX_LENGTH} characters.`
    }
    if (!/^\d+$/.test(displayOrder.trim()) || Number(displayOrder.trim()) > DISPLAY_ORDER_MAX) {
      found.displayOrder = `Enter a whole number from 0 to ${DISPLAY_ORDER_MAX}.`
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
        code,
        name: name.trim(),
        description: description.trim() || null,
        displayOrder: Number(displayOrder.trim()),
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
      {level ? (
        <p>
          <span className={formStyles.label}>Code</span> {level.code} <span className={styles.muted}>(cannot be changed)</span>
        </p>
      ) : (
        <FormField
          label="Code"
          name="code"
          hint="For example SENIOR. Uppercase letters, digits and underscores. It cannot be changed later."
          autoComplete="off"
          value={code}
          onChange={(event) => setCode(event.target.value)}
          error={errors.code}
        />
      )}
      <FormField label="Name" name="name" value={name} onChange={(event) => setName(event.target.value)} error={errors.name} />
      <TextAreaField
        label="Description (optional)"
        name="description"
        value={description}
        onChange={(event) => setDescription(event.target.value)}
        error={errors.description}
      />
      <FormField
        label="Display order"
        name="displayOrder"
        type="number"
        min={0}
        step={1}
        inputMode="numeric"
        hint="Levels are listed from the lowest number."
        value={displayOrder}
        onChange={(event) => setDisplayOrder(event.target.value)}
        error={errors.displayOrder}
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
