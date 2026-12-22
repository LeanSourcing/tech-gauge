import { useState } from 'react'
import { ApiError, errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import { saveEvaluation, submitEvaluation } from '../api'
import {
  draftOf,
  formField,
  missingForSubmission,
  requestOf,
  sameContent,
  type EvaluatedCompetency,
  type Evaluation,
  type EvaluationDraft,
} from '../types'

/**
 * The state of the interviewer's draft (F4, F5): the content being edited, saving it whole, the errors of a save, a
 * stale version, what is missing before a submission, and the submission itself, which saves unsaved changes first.
 */
export function useEvaluationForm(initial: Evaluation, competencies: readonly EvaluatedCompetency[], onSubmitted: (evaluation: Evaluation) => void) {
  const [saved, setSaved] = useState(initial)
  const [draft, setDraft] = useState(() => draftOf(initial, competencies))
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  // Once the interviewer asked to submit, what is missing follows the draft until it is complete
  const [checked, setChecked] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [busy, setBusy] = useState<'saving' | 'submitting' | null>(null)
  const [notice, setNotice] = useState<string | null>(null)
  const changed = !sameContent(draft, draftOf(saved, competencies))
  const missing = checked ? missingForSubmission(draft, competencies) : []
  useUnsavedChangesWarning(changed)

  function change(update: (current: EvaluationDraft) => EvaluationDraft) {
    setDraft(update)
    setNotice(null)
  }

  function clearMessages() {
    setErrors({})
    setFormError(null)
    setStale(false)
    setChecked(false)
    setNotice(null)
  }

  function fail(error: unknown) {
    if (isStaleVersion(error)) {
      setStale(true)
      return
    }
    if (error instanceof ApiError && error.status === 404) {
      // The same words for every reason, like the workspace's, rather than the backend's message, which names the ID
      setFormError('This evaluation is no longer available to you, for example because the interview was cancelled. Reload the page.')
      return
    }
    // A conflict names the rule that was broken, such as a submission with something missing
    const { byField, other } = fieldErrors(error, (path) => formField(path, draft))
    setErrors(byField)
    setFormError(other[0] ?? (Object.keys(byField).length > 0 ? 'Your draft was not saved. Correct the marked fields and save again.' : errorMessage(error)))
  }

  /** Saves the draft when it changed; resolves to the saved evaluation, or null when the save failed. */
  async function persist(): Promise<Evaluation | null> {
    if (!changed) {
      return saved
    }
    try {
      const result = await saveEvaluation(saved.id, requestOf(draft, saved.version))
      setSaved(result)
      setDraft(draftOf(result, competencies))
      return result
    } catch (error) {
      fail(error)
      return null
    }
  }

  async function save() {
    // The buttons stay enabled, so that they keep the focus; clicks while busy are ignored
    if (busy !== null) {
      return
    }
    clearMessages()
    setBusy('saving')
    const result = await persist()
    setBusy(null)
    if (result) {
      setNotice('Draft saved.')
    }
  }

  /** Lists what is missing, or asks to confirm the submission. */
  function requestSubmission() {
    if (busy !== null) {
      return
    }
    clearMessages()
    setChecked(true)
    setConfirming(missingForSubmission(draft, competencies).length === 0)
  }

  async function submit() {
    setBusy('submitting')
    const current = await persist()
    if (!current) {
      setBusy(null)
      setConfirming(false)
      return
    }
    try {
      onSubmitted(await submitEvaluation(current.id, current.version))
    } catch (error) {
      fail(error)
      setBusy(null)
      setConfirming(false)
    }
  }

  return {
    saved,
    draft,
    change,
    changed,
    errors,
    formError,
    stale,
    missing,
    notice,
    busy,
    save,
    confirming,
    requestSubmission,
    cancelSubmission: () => setConfirming(false),
    submit,
  }
}
