import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { FormField, SelectField, TextAreaField } from '../../../shared/components/FormField'
import styles from '../../../shared/styles/pages.module.css'
import {
  CATEGORY_LABELS,
  COMPETENCY_CATEGORIES,
  CRITERIA_MAX_LENGTH,
  DESCRIPTION_MAX_LENGTH,
  NAME_MAX_LENGTH,
  type Competency,
  type CompetencyCategory,
  type CreateCompetencyRequest,
} from '../types'

const FIELDS = ['name', 'description', 'category', 'evaluationCriteria'] as const

interface CompetencyFormProps {
  /** The competency being edited; without it, the form creates a new one. */
  competency?: Competency
  submitLabel: string
  onSubmit: (values: CreateCompetencyRequest) => Promise<void>
  onCancel: () => void
  /** Loads the latest version after someone else saved the competency first. */
  onReload?: () => void
}

/**
 * Creates or edits a competency. Only required fields and lengths are checked here; the backend checks everything
 * and its field errors are shown next to the fields.
 */
export function CompetencyForm({ competency, submitLabel, onSubmit, onCancel, onReload }: CompetencyFormProps) {
  const [name, setName] = useState(competency?.name ?? '')
  const [category, setCategory] = useState<string>(competency?.category ?? '')
  const [description, setDescription] = useState(competency?.description ?? '')
  const [criteria, setCriteria] = useState(competency?.evaluationCriteria ?? '')
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)

  function validate(): Record<string, string> {
    const found: Record<string, string> = {}
    if (!name.trim()) {
      found.name = 'Enter a name.'
    } else if (name.trim().length > NAME_MAX_LENGTH) {
      found.name = `Use at most ${NAME_MAX_LENGTH} characters.`
    }
    if (!COMPETENCY_CATEGORIES.includes(category as CompetencyCategory)) {
      found.category = 'Choose a category.'
    }
    if (description.trim().length > DESCRIPTION_MAX_LENGTH) {
      found.description = `Use at most ${DESCRIPTION_MAX_LENGTH} characters.`
    }
    if (!criteria.trim()) {
      found.evaluationCriteria = 'Enter the evaluation criteria.'
    } else if (criteria.trim().length > CRITERIA_MAX_LENGTH) {
      found.evaluationCriteria = `Use at most ${CRITERIA_MAX_LENGTH} characters.`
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
        category: category as CompetencyCategory,
        evaluationCriteria: criteria.trim(),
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
        hint="Unique among active competencies."
        value={name}
        onChange={(event) => setName(event.target.value)}
        error={errors.name}
      />
      <SelectField
        label="Category"
        name="category"
        value={category}
        onChange={(event) => setCategory(event.target.value)}
        error={errors.category}
      >
        <option value="">Choose a category</option>
        {COMPETENCY_CATEGORIES.map((value) => (
          <option key={value} value={value}>
            {CATEGORY_LABELS[value]}
          </option>
        ))}
      </SelectField>
      <TextAreaField
        label="Description (optional)"
        name="description"
        value={description}
        onChange={(event) => setDescription(event.target.value)}
        error={errors.description}
      />
      <TextAreaField
        label="Evaluation criteria"
        name="evaluationCriteria"
        hint="How interviewers judge this competency. Only technical administrators can see it."
        rows={8}
        value={criteria}
        onChange={(event) => setCriteria(event.target.value)}
        error={errors.evaluationCriteria}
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
