import styles from './States.module.css'

export function EmptyState({ message }: { message: string }) {
  return <p className={styles.state}>{message}</p>
}
