import styles from './StatusBadge.module.css'

export type BadgeTone = 'success' | 'warning' | 'neutral'

interface StatusBadgeProps {
  tone: BadgeTone
  children: string
}

/** A status shown as a coloured label. The text carries the meaning; the colour only supports it. */
export function StatusBadge({ tone, children }: StatusBadgeProps) {
  return <span className={`${styles.badge} ${styles[tone]}`}>{children}</span>
}

/** For records that are active or inactive. */
export function ActiveBadge({ active }: { active: boolean }) {
  return <StatusBadge tone={active ? 'success' : 'neutral'}>{active ? 'Active' : 'Inactive'}</StatusBadge>
}
