import type { BadgeTone } from '../components/StatusBadge'

/**
 * `QuestionStatus` and `TemplateStatus` from the backend: the same lifecycle. Shared because questions and interview
 * templates both use it, and features never import from each other.
 */
export const LIFECYCLE_STATUSES = ['DRAFT', 'ACTIVE', 'ARCHIVED'] as const
export type LifecycleStatus = (typeof LIFECYCLE_STATUSES)[number]

export const STATUS_LABELS: Record<LifecycleStatus, string> = {
  DRAFT: 'Draft',
  ACTIVE: 'Active',
  ARCHIVED: 'Archived',
}

/** How each status is shown as a badge: active is in use, a draft still needs work, archived is no longer used. */
export const STATUS_TONES: Record<LifecycleStatus, BadgeTone> = {
  DRAFT: 'warning',
  ACTIVE: 'success',
  ARCHIVED: 'neutral',
}

/** The status changes the backend allows, as offered on the details pages. Nothing returns to DRAFT. */
export const STATUS_ACTIONS: Record<LifecycleStatus, readonly { target: LifecycleStatus; label: string }[]> = {
  DRAFT: [
    { target: 'ACTIVE', label: 'Activate' },
    { target: 'ARCHIVED', label: 'Archive' },
  ],
  ACTIVE: [{ target: 'ARCHIVED', label: 'Archive' }],
  ARCHIVED: [{ target: 'ACTIVE', label: 'Reactivate' }],
}
