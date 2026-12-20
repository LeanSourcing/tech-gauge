import styles from './States.module.css'

/** Announced to screen readers while data loads. */
export function LoadingState({ label }: { label: string }) {
  return (
    <p role="status" className={styles.loading}>
      {label}…
    </p>
  )
}
