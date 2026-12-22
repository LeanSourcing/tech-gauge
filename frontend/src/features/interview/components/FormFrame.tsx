import { useState, type FormEvent, type ReactNode } from 'react'
import { ConfirmDialog } from '../../../shared/components/ConfirmDialog'
import { ConflictMessage } from '../../../shared/components/ConflictMessage'
import styles from '../../../shared/styles/pages.module.css'

interface FormFrameProps {
  onSubmit: (event: FormEvent<HTMLFormElement>) => void
  submitLabel: string
  submitting: boolean
  /** Saving waits, for example until the interviewer options have loaded. */
  submitDisabled?: boolean
  changed: boolean
  stale: boolean
  formError: string | null
  /** What is lost, for the discard dialog, such as "the new interview". */
  subject: string
  onCancel: () => void
  /** Loads the latest version after someone else changed the interview first. */
  onReload?: () => void
  children: ReactNode
}

/** The frame of an interview form: messages, the fields, Save and Cancel, which asks before changes are lost. */
export function FormFrame({ onSubmit, submitLabel, submitting, submitDisabled = false, changed, stale, formError, subject, onCancel, onReload, children }: FormFrameProps) {
  const [discarding, setDiscarding] = useState(false)
  return (
    <form noValidate onSubmit={onSubmit} className={styles.form}>
      {stale && onReload && <ConflictMessage onReload={onReload} />}
      {formError && (
        <p role="alert" className={styles.error}>
          {formError}
        </p>
      )}
      {children}
      <div className={styles.actions}>
        <button type="submit" disabled={submitting || submitDisabled}>
          {submitting ? 'Saving…' : submitLabel}
        </button>
        <button type="button" className="secondary" onClick={() => (changed ? setDiscarding(true) : onCancel())} disabled={submitting}>
          Cancel
        </button>
      </div>
      <ConfirmDialog
        open={discarding}
        title="Discard your changes?"
        message={`Your changes to ${subject} have not been saved.`}
        confirmLabel="Discard changes"
        cancelLabel="Keep editing"
        onConfirm={() => {
          setDiscarding(false)
          onCancel()
        }}
        onCancel={() => setDiscarding(false)}
      />
    </form>
  )
}
