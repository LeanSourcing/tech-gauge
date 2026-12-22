import { useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import { formField } from '../types'

/**
 * The state of an interview form around its fields: field errors (the browser's checks, then the backend's), a
 * message for refusals without a field, a stale version, and the warning before unsaved changes are lost.
 */
export function useInterviewForm(changed: boolean) {
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  useUnsavedChangesWarning(changed && !submitting)

  /** Runs the checks; when they pass, sends. `send` navigates away on success. */
  function submit(validate: () => Record<string, string>, send: () => Promise<void>) {
    return async (event: FormEvent<HTMLFormElement>) => {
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
        await send()
      } catch (error) {
        if (isStaleVersion(error)) {
          setStale(true)
        } else {
          // A conflict names the rule that was broken, such as an application on hold
          const { byField, other } = fieldErrors(error, formField)
          setErrors(byField)
          setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
        }
      } finally {
        setSubmitting(false)
      }
    }
  }

  return { errors, formError, stale, submitting, submit }
}
