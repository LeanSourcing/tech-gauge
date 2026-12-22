import { useEffect, useId, useRef } from 'react'
import styles from './ConfirmDialog.module.css'

interface ConfirmDialogProps {
  open: boolean
  title: string
  message: string
  confirmLabel: string
  /** The button that closes the dialog without the action, when "Cancel" would be unclear. */
  cancelLabel?: string
  /** Disables the buttons while the confirmed action runs. */
  busy?: boolean
  onConfirm: () => void
  onCancel: () => void
}

/**
 * Asks the user to confirm an action, in a modal native `<dialog>`. Escape cancels; when the dialog closes, the focus
 * returns to the element that had it before, usually the button that opened it.
 */
export function ConfirmDialog({ open, title, message, confirmLabel, cancelLabel = 'Cancel', busy = false, onConfirm, onCancel }: ConfirmDialogProps) {
  const dialog = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const messageId = useId()

  useEffect(() => {
    const element = dialog.current
    if (!open || !element) {
      return
    }
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    element.showModal()
    // The safe choice first; set here rather than with autoFocus, which would run before the opener is known
    element.querySelector<HTMLButtonElement>('button')?.focus()
    return () => {
      element.close()
      opener?.focus()
    }
  }, [open])

  return (
    <dialog
      ref={dialog}
      className={styles.dialog}
      aria-labelledby={titleId}
      aria-describedby={messageId}
      onCancel={(event) => {
        event.preventDefault()
        if (!busy) {
          onCancel()
        }
      }}
    >
      {open && (
        <>
          <h2 id={titleId}>{title}</h2>
          <p id={messageId}>{message}</p>
          <div className={styles.actions}>
            <button type="button" onClick={onCancel} disabled={busy}>
              {cancelLabel}
            </button>
            <button type="button" className={styles.confirm} onClick={onConfirm} disabled={busy}>
              {confirmLabel}
            </button>
          </div>
        </>
      )}
    </dialog>
  )
}
