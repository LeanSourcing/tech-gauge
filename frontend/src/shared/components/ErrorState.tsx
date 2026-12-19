import { errorMessage } from '../api/problem'
import styles from './States.module.css'

interface ErrorStateProps {
  error: unknown
  onRetry?: () => void
}

/** A failed request, with the option to try again. */
export function ErrorState({ error, onRetry }: ErrorStateProps) {
  return (
    <div role="alert" className={styles.error}>
      <p>{errorMessage(error)}</p>
      {onRetry && (
        <p>
          <button type="button" onClick={onRetry}>
            Try again
          </button>
        </p>
      )}
    </div>
  )
}
