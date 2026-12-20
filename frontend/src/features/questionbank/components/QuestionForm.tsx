import { useEffect, useRef, useState, type FormEvent } from 'react'
import { errorMessage, fieldErrors, isStaleVersion } from '../../../shared/api/problem'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import { useUnsavedChangesWarning } from '../../../shared/hooks/useUnsavedChangesWarning'
import styles from '../../../shared/styles/pages.module.css'
import type { CreateQuestionRequest, Question, QuestionContentRequest, QuestionMetadataRequest } from '../types'
import { ContentFields } from './ContentFields'
import { MetadataFields } from './MetadataFields'
import {
  formFieldOf,
  initialContent,
  initialMetadata,
  toContentRequest,
  toMetadataRequest,
  validateContent,
  validateMetadata,
  type ContentValues,
  type FormErrors,
  type MetadataValues,
} from './questionValues'

interface CommonProps {
  submitLabel: string
  onCancel: () => void
  /** Loads the latest version after someone else saved the question first. */
  onReload?: () => void
}

type QuestionFormProps = CommonProps &
  (
    | { parts: 'all'; question?: undefined; onSubmit: (request: CreateQuestionRequest) => Promise<void> }
    | { parts: 'metadata'; question: Question; onSubmit: (request: QuestionMetadataRequest) => Promise<void> }
    | { parts: 'content'; question: Question; onSubmit: (request: QuestionContentRequest) => Promise<void> }
  )

/**
 * A new question (metadata and content), the metadata of an existing one, or a new content version, which starts
 * from the current content. The form warns before its changes are lost (FRN-04 Q3) and moves the focus to the first
 * error after a failed save.
 */
export function QuestionForm(props: QuestionFormProps) {
  const { parts, question, submitLabel, onCancel, onReload } = props
  const [initial] = useState(() => ({
    metadata: initialMetadata(question),
    content: initialContent(parts === 'content' ? question.currentVersion : undefined),
  }))
  const [metadata, setMetadata] = useState<MetadataValues>(initial.metadata)
  const [content, setContent] = useState<ContentValues>(initial.content)
  const [errors, setErrors] = useState<FormErrors>({})
  const [formError, setFormError] = useState<string | null>(null)
  const [stale, setStale] = useState(false)
  const [submitting, setSubmitting] = useState(false)
  const [discarding, setDiscarding] = useState(false)
  const [errorsShown, setErrorsShown] = useState(0)
  const form = useRef<HTMLFormElement>(null)

  const changed = JSON.stringify({ metadata, content }) !== JSON.stringify(initial)
  useUnsavedChangesWarning(changed)

  // After a failed save, the first invalid field takes the focus, so that its error is read
  useEffect(() => {
    if (errorsShown > 0) {
      form.current?.querySelector<HTMLElement>('[aria-invalid="true"]')?.focus()
    }
  }, [errorsShown])

  function showErrors(found: FormErrors) {
    setErrors(found)
    setErrorsShown((count) => count + 1)
  }

  async function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    const found = {
      ...(parts === 'content' ? {} : validateMetadata(metadata)),
      ...(parts === 'metadata' ? {} : validateContent(content)),
    }
    setFormError(null)
    setStale(false)
    showErrors(found)
    if (Object.keys(found).length > 0) {
      return
    }
    // Compared as sent: the content is trimmed, so a change of spaces alone would save an identical version
    if (parts === 'content' && JSON.stringify(toContentRequest(content)) === JSON.stringify(toContentRequest(initial.content))) {
      setFormError('Change the content before saving a new version.')
      return
    }
    const sentFollowUps = content.followUps
    setSubmitting(true)
    try {
      if (props.parts === 'all') {
        await props.onSubmit({ ...toMetadataRequest(metadata), content: toContentRequest(content) })
      } else if (props.parts === 'metadata') {
        await props.onSubmit(toMetadataRequest(metadata))
      } else {
        await props.onSubmit(toContentRequest(content))
      }
    } catch (error) {
      if (isStaleVersion(error)) {
        setStale(true)
      } else {
        const { byField, other } = fieldErrors(error, (path) => formFieldOf(path, sentFollowUps))
        showErrors(byField)
        setFormError(other[0] ?? (Object.keys(byField).length > 0 ? null : errorMessage(error)))
      }
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <form ref={form} noValidate onSubmit={handleSubmit} className={styles.form}>
      {stale && onReload && <ConflictMessage onReload={onReload} />}
      {formError && (
        <p role="alert" className={styles.error}>
          {formError}
        </p>
      )}
      {Object.keys(errors).length > 0 && (
        <p role="alert" className={styles.error}>
          Some fields have errors. They are shown next to the fields.
        </p>
      )}
      {parts === 'all' && <h2>Details</h2>}
      {parts !== 'content' && (
        <MetadataFields
          values={metadata}
          errors={errors}
          onChange={(changes) => setMetadata((current) => ({ ...current, ...changes }))}
          question={question}
        />
      )}
      {parts === 'all' && (
        <>
          <h2>Content</h2>
          <p className={styles.muted}>Saving a change to the content later creates a new version; interviews keep the version they used.</p>
        </>
      )}
      {parts !== 'metadata' && (
        <ContentFields
          values={content}
          errors={errors}
          onChange={(changes) => setContent((current) => ({ ...current, ...changes }))}
        />
      )}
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
        message="Your changes to this question have not been saved."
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
