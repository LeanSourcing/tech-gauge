import styles from './States.module.css'

/** Shown for a 409 version conflict: someone else saved the item first. */
export function ConflictMessage({ onReload }: { onReload: () => void }) {
  return (
    <div role="alert" className={styles.error}>
      <p>Someone else changed this item while you were editing it. Your changes were not saved.</p>
      <p>
        <button type="button" onClick={onReload}>
          Load the latest version
        </button>
      </p>
    </div>
  )
}
