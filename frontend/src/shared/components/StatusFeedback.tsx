import { errorMessage, isStaleVersion } from '../api/problem'
import { ConflictMessage } from './ConflictMessage'
import styles from '../styles/pages.module.css'

interface StatusFeedbackProps {
  notice: string | null
  error: unknown
  onReload: () => void
}

/**
 * The outcome of an action on a details page. The status region is always present, so that screen readers announce
 * the messages put into it. A stale version offers the latest version; other failures are explained.
 */
export function StatusFeedback({ notice, error, onReload }: StatusFeedbackProps) {
  return (
    <>
      <p role="status" className={styles.notice}>
        {notice}
      </p>
      {error !== null &&
        (isStaleVersion(error) ? (
          <ConflictMessage onReload={onReload} />
        ) : (
          <p role="alert" className={styles.error}>
            {errorMessage(error)}
          </p>
        ))}
    </>
  )
}
