/** The audit log (Step 51, AUD O1-O10), as `GET /audit-logs` returns it (Step 50, N1-N10). */

export const AUDIT_ENTITY_TYPES = [
  'USER',
  'CANDIDATE',
  'CANDIDATE_APPLICATION',
  'INTERVIEW',
  'EVALUATION',
  'HIRING_DECISION',
  'SENIORITY_LEVEL',
  'COMPETENCY',
  'ENGINEERING_ROLE',
  'QUESTION',
  'INTERVIEW_TEMPLATE',
] as const

export type AuditEntityType = (typeof AUDIT_ENTITY_TYPES)[number]

export const AUDIT_ENTITY_LABELS: Record<AuditEntityType, string> = {
  USER: 'User',
  CANDIDATE: 'Candidate',
  CANDIDATE_APPLICATION: 'Application',
  INTERVIEW: 'Interview',
  EVALUATION: 'Evaluation',
  HIRING_DECISION: 'Hiring decision',
  SENIORITY_LEVEL: 'Seniority level',
  COMPETENCY: 'Competency',
  ENGINEERING_ROLE: 'Engineering role',
  QUESTION: 'Question',
  INTERVIEW_TEMPLATE: 'Interview template',
}

export interface AuditActionInfo {
  code: string
  label: string
  entityType: AuditEntityType
}

function actions(entityType: AuditEntityType, list: [string, string][]): AuditActionInfo[] {
  return list.map(([code, label]) => ({ code, label, entityType }))
}

/**
 * The backend's `AuditAction` codes (O6), grouped by the kind of record they concern. An action the
 * backend adds later shows its code until it is listed here.
 */
export const AUDIT_ACTIONS: readonly AuditActionInfo[] = [
  ...actions('USER', [
    ['USER_CREATED', 'User created'],
    ['USER_UPDATED', 'User updated'],
    ['USER_ROLES_CHANGED', 'User roles changed'],
    ['USER_ACTIVATED', 'User activated'],
    ['USER_DEACTIVATED', 'User deactivated'],
    ['USER_PASSWORD_RESET', 'Password reset'],
    ['USER_PASSWORD_CHANGED', 'Own password changed'],
    ['FIRST_ADMINISTRATOR_CREATED', 'First administrator created'],
  ]),
  ...actions('CANDIDATE', [
    ['CANDIDATE_CREATED', 'Candidate created'],
    ['CANDIDATE_UPDATED', 'Candidate updated'],
  ]),
  ...actions('CANDIDATE_APPLICATION', [
    ['APPLICATION_ADDED', 'Application added'],
    ['APPLICATION_UPDATED', 'Application updated'],
    ['APPLICATION_STATUS_CHANGED', 'Application status changed'],
  ]),
  ...actions('INTERVIEW', [
    ['INTERVIEW_CREATED', 'Interview created'],
    ['INTERVIEW_UPDATED', 'Interview updated'],
    ['INTERVIEWERS_CHANGED', 'Interviewers changed'],
    ['HIRING_MANAGERS_CHANGED', 'Hiring managers changed'],
    ['INTERVIEW_STATUS_CHANGED', 'Interview status changed'],
    ['INTERVIEW_WORKSPACE_VIEWED', 'Workspace opened'],
  ]),
  ...actions('EVALUATION', [['EVALUATION_SUBMITTED', 'Evaluation submitted']]),
  ...actions('HIRING_DECISION', [['HIRING_DECISION_RECORDED', 'Hiring decision recorded']]),
  ...actions('SENIORITY_LEVEL', [
    ['SENIORITY_LEVEL_CREATED', 'Seniority level created'],
    ['SENIORITY_LEVEL_UPDATED', 'Seniority level updated'],
    ['SENIORITY_LEVEL_STATUS_CHANGED', 'Seniority level status changed'],
  ]),
  ...actions('COMPETENCY', [
    ['COMPETENCY_CREATED', 'Competency created'],
    ['COMPETENCY_UPDATED', 'Competency updated'],
    ['COMPETENCY_STATUS_CHANGED', 'Competency status changed'],
  ]),
  ...actions('ENGINEERING_ROLE', [
    ['ENGINEERING_ROLE_CREATED', 'Engineering role created'],
    ['ENGINEERING_ROLE_UPDATED', 'Engineering role updated'],
    ['ENGINEERING_ROLE_STATUS_CHANGED', 'Engineering role status changed'],
    ['ROLE_COMPETENCIES_CHANGED', 'Role competencies changed'],
  ]),
  ...actions('QUESTION', [
    ['QUESTION_CREATED', 'Question created'],
    ['QUESTION_UPDATED', 'Question updated'],
    ['QUESTION_VERSION_CREATED', 'Question version created'],
    ['QUESTION_STATUS_CHANGED', 'Question status changed'],
  ]),
  ...actions('INTERVIEW_TEMPLATE', [
    ['TEMPLATE_CREATED', 'Template created'],
    ['TEMPLATE_UPDATED', 'Template updated'],
    ['TEMPLATE_STATUS_CHANGED', 'Template status changed'],
    ['TEMPLATE_COMPETENCIES_CHANGED', 'Template competencies changed'],
    ['TEMPLATE_QUESTIONS_CHANGED', 'Template questions changed'],
  ]),
]

export const AUDIT_ACTION_CODES: readonly string[] = AUDIT_ACTIONS.map((action) => action.code)

export interface AuditActor {
  id: number
  firstName: string
  lastName: string
}

export interface AuditEntry {
  id: number
  occurredAt: string
  /** Null when the application itself acted, such as the first administrator created at startup. */
  actor: AuditActor | null
  action: string
  entityType: string
  entityId: number
  requestId: string | null
  /** IDs, codes and the names of changed fields, never values. */
  details: Record<string, unknown> | null
}

export interface AuditQuery {
  actorUserId?: number
  action?: string
  entityType?: string
  entityId?: number
  from?: string
  to?: string
  direction?: 'ASC'
  page: number
}

export function actionLabel(code: string): string {
  return AUDIT_ACTIONS.find((action) => action.code === code)?.label ?? code
}

export function entityLabel(code: string): string {
  return (AUDIT_ENTITY_LABELS as Record<string, string>)[code] ?? code
}

/** The catalogue's pages, which technical administrators can open (O3); other records have none for them. */
const RECORD_PATHS: Partial<Record<AuditEntityType, string>> = {
  SENIORITY_LEVEL: '/seniority-levels',
  COMPETENCY: '/competencies',
  ENGINEERING_ROLE: '/engineering-roles',
  QUESTION: '/questions',
  INTERVIEW_TEMPLATE: '/interview-templates',
}

export function recordPath(entityType: string, id: number): string | null {
  const base = (RECORD_PATHS as Record<string, string | undefined>)[entityType]
  return base ? `${base}/${id}` : null
}

/** A field or key name in words: `internalNotes` as "internal notes", `interviewerIds` as "interviewer IDs". */
export function words(name: string): string {
  return name
    .replace(/([a-z0-9])([A-Z])/g, '$1 $2')
    .toLowerCase()
    .replace(/\bids\b/g, 'IDs')
    .replace(/\bid\b/g, 'ID')
}

function value(item: unknown): string {
  if (typeof item === 'boolean') {
    return item ? 'yes' : 'no'
  }
  if (item === null || item === undefined) {
    return 'none'
  }
  return typeof item === 'object' ? JSON.stringify(item) : String(item)
}

function statusValue(item: unknown): string {
  if (typeof item === 'boolean') {
    return item ? 'active' : 'inactive'
  }
  return Array.isArray(item) ? (item.length > 0 ? item.map(value).join(', ') : 'none') : value(item)
}

const LIST_KEYS = ['added', 'removed', 'changed'] as const

/** What the IDs added, removed and changed are, by action; field names in `changed` need no name. */
const LIST_ITEMS: Record<string, string> = {
  INTERVIEWERS_CHANGED: 'Interviewers',
  HIRING_MANAGERS_CHANGED: 'Hiring managers',
  ROLE_COMPETENCIES_CHANGED: 'Competencies',
  TEMPLATE_COMPETENCIES_CHANGED: 'Competencies',
  TEMPLATE_QUESTIONS_CHANGED: 'Questions',
}

/**
 * The details as lines of text (O5): the changed fields in words, "from" and "to" together (true and false as active
 * and inactive), the IDs added, removed and changed, named after what they are, and whether a list was reordered.
 * Empty lists are left out; any other key is shown as it is.
 */
export function detailLines(details: Record<string, unknown> | null, action = ''): string[] {
  if (!details) {
    return []
  }
  const lines: string[] = []
  if ('from' in details || 'to' in details) {
    lines.push(`From ${statusValue(details.from)} to ${statusValue(details.to)}`)
  }
  for (const key of LIST_KEYS) {
    const items = details[key]
    if (Array.isArray(items) && items.length > 0) {
      const fieldNames = items.every((item) => typeof item === 'string')
      const shown = items.map((item) => (fieldNames ? words(String(item)) : value(item)))
      const itemName = fieldNames ? undefined : LIST_ITEMS[action]
      const name = itemName ? `${itemName} ${key}` : `${key[0].toUpperCase()}${key.slice(1)}`
      lines.push(`${name}: ${shown.join(', ')}`)
    }
  }
  if (details.reordered === true) {
    lines.push('Reordered')
  }
  for (const [key, item] of Object.entries(details)) {
    if (['from', 'to', 'reordered', ...LIST_KEYS].includes(key)) {
      continue
    }
    const text = Array.isArray(item) ? (item.length > 0 ? item.map(value).join(', ') : 'none') : value(item)
    const name = words(key)
    lines.push(`${name[0].toUpperCase()}${name.slice(1)}: ${text}`)
  }
  return lines
}

export function actorName(actor: AuditActor | null): string {
  return actor ? `${actor.firstName} ${actor.lastName}` : 'The application'
}
