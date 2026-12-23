import { useRef, useState } from 'react'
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
  type EvaluatedQuestion,
  type Evaluation,
  type EvaluationDraft,
} from '../types'

/** The draft with the calculated competency scores of a saved evaluation (D3); the other content stays as it is. */
function withCalculatedScores(draft: EvaluationDraft, saved: Evaluation): EvaluationDraft {
  return {
    ...draft,
    scores: draft.scores.map((score) =>
      score.calculated ? { ...score, score: saved.scores.find((item) => item.competencyId === score.competencyId)?.score ?? null } : score,
    ),
  }
}

/**
 * The state of the interviewer's draft (F4, F5, W2-W5): the content being edited, saving it whole (on request or in
 * the background when the step changes), the errors of a save, a stale version, what is missing before a submission,
 * and the submission itself, which saves unsaved changes first.
 *
 * Saves run one at a time. A save requested while another runs waits for it and then saves what is new. The fields stay
 * editable while a save runs: when it returns, the draft becomes the saved content only if nothing was typed meanwhile;
 * otherwise the newer typing stays, still unsaved, against the new version.
 */
export function useEvaluationForm(
  initial: Evaluation,
  competencies: readonly EvaluatedCompetency[],
  questions: readonly EvaluatedQuestion[],
  onSubmitted: (evaluation: Evaluation) => void,
) {
  const [saved, setSavedState] = useState(initial)
  const [draft, setDraftState] = useState(() => draftOf(initial, competencies))
  // The latest values for saves that start after an await, when the render that started them is outdated
  const savedRef = useRef(initial)
  const draftRef = useRef(draft)
  const running = useRef<Promise<Evaluation | null> | null>(null)
  // The content of the last save that was refused: not sent again in the background until it changes
  const refused = useRef<EvaluationDraft | null>(null)
  const [saving, setSaving] = useState(false)
  const [errors, setErrors] = useState<Record<string, string>>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  // Once the interviewer asked to submit, what is missing follows the draft until it is complete
  const [checked, setChecked] = useState(false)
  const [confirming, setConfirming] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [notice, setNotice] = useState<string | null>(null)
  const changed = !sameContent(draft, draftOf(saved, competencies))
  const missing = checked ? missingForSubmission(draft, competencies, questions) : []
  useUnsavedChangesWarning(changed || saving)

  function setDraft(next: EvaluationDraft) {
    draftRef.current = next
    setDraftState(next)
  }

  function setSaved(next: Evaluation) {
    savedRef.current = next
    setSavedState(next)
  }

  function change(update: (current: EvaluationDraft) => EvaluationDraft) {
    setDraft(update(draftRef.current))
    setNotice(null)
  }

  function clearErrors() {
    setErrors({})
    setFormError(null)
    setStale(false)
  }

  function fail(error: unknown, sent: EvaluationDraft) {
    refused.current = sent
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
    const { byField, other } = fieldErrors(error, (path) => formField(path, sent))
    setErrors(byField)
    setFormError(other[0] ?? (Object.keys(byField).length > 0 ? 'Your draft was not saved. Correct the marked fields and save again.' : errorMessage(error)))
  }

  /** Saves the draft when it changed; resolves to the saved evaluation, or null when the save failed. */
  async function persist(): Promise<Evaluation | null> {
    while (running.current) {
      await running.current
    }
    const sent = draftRef.current
    const base = savedRef.current
    if (sameContent(sent, draftOf(base, competencies))) {
      return base
    }
    const run = (async () => {
      try {
        const result = await saveEvaluation(base.id, requestOf(sent, base.version))
        refused.current = null
        setSaved(result)
        if (sameContent(draftRef.current, sent)) {
          // As stored, for example with surrounding spaces removed
          setDraft(draftOf(result, competencies))
        } else {
          // Typed meanwhile: that typing stays, with the scores the backend calculated (never sent, so still unsaved)
          setDraft(withCalculatedScores(draftRef.current, result))
        }
        return result
      } catch (error) {
        fail(error, sent)
        return null
      }
    })()
    running.current = run
    setSaving(true)
    try {
      return await run
    } finally {
      running.current = null
      setSaving(false)
    }
  }

  /** Saves on request ("Save draft"). */
  async function save() {
    if (submitting) {
      return
    }
    clearErrors()
    setChecked(false)
    setNotice(null)
    if (await persist()) {
      announceSaved()
    }
  }

  /** "Draft saved." only when nothing was typed during the save, never next to "Unsaved changes". */
  function announceSaved() {
    if (sameContent(draftRef.current, draftOf(savedRef.current, competencies))) {
      setNotice('Draft saved.')
    }
  }

  /**
   * Saves in the background when the interviewer moves to another step (W2), if there is something to save. Not while a
   * stale version is shown: that save would be refused again, and the interviewer decides by loading the latest one.
   * Neither is the content of a refused save sent again, until it changes (review of Step 38); "Save draft" still does.
   */
  async function saveInBackground() {
    const current = draftRef.current
    if (
      submitting ||
      stale ||
      sameContent(current, draftOf(savedRef.current, competencies)) ||
      (refused.current !== null && sameContent(current, refused.current))
    ) {
      return
    }
    clearErrors()
    setNotice(null)
    if (await persist()) {
      announceSaved()
    }
  }

  /** Lists what is missing, or asks to confirm the submission. */
  function requestSubmission() {
    if (submitting) {
      return
    }
    clearErrors()
    setNotice(null)
    setChecked(true)
    setConfirming(missingForSubmission(draftRef.current, competencies, questions).length === 0)
  }

  async function submit() {
    setSubmitting(true)
    const current = await persist()
    if (!current) {
      setSubmitting(false)
      setConfirming(false)
      return
    }
    try {
      onSubmitted(await submitEvaluation(current.id, current.version))
    } catch (error) {
      fail(error, draftRef.current)
      setSubmitting(false)
      setConfirming(false)
    }
  }

  return {
    saved,
    draft,
    change,
    changed,
    saving,
    errors,
    formError,
    stale,
    missing,
    notice,
    submitting,
    save,
    saveInBackground,
    confirming,
    requestSubmission,
    cancelSubmission: () => setConfirming(false),
    submit,
  }
}

export type EvaluationForm = ReturnType<typeof useEvaluationForm>
