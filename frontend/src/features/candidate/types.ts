import type { BadgeTone } from '../../shared/components/StatusBadge'

/** `ApplicationStatus` from the backend. NEW, IN_PROCESS and ON_HOLD are open; the others close the application. */
export const APPLICATION_STATUSES = ['NEW', 'IN_PROCESS', 'ON_HOLD', 'HIRED', 'REJECTED', 'WITHDRAWN'] as const
export type ApplicationStatus = (typeof APPLICATION_STATUSES)[number]

export const APPLICATION_STATUS_LABELS: Record<ApplicationStatus, string> = {
  NEW: 'New',
  IN_PROCESS: 'In process',
  ON_HOLD: 'On hold',
  HIRED: 'Hired',
  REJECTED: 'Rejected',
  WITHDRAWN: 'Withdrawn',
}

/** Open applications are in use, one on hold waits, closed ones are done; the text carries the meaning. */
export const APPLICATION_STATUS_TONES: Record<ApplicationStatus, BadgeTone> = {
  NEW: 'success',
  IN_PROCESS: 'success',
  ON_HOLD: 'warning',
  HIRED: 'success',
  REJECTED: 'neutral',
  WITHDRAWN: 'neutral',
}

/** `EngineeringRoleReference`: `active` is false when the role was deactivated after the application. */
export interface EngineeringRoleReference {
  id: number
  name: string
  seniorityLevelId: number
  defaultDurationMinutes: number
  active: boolean
}

/** An application in the list. */
export interface ApplicationSummary {
  id: number
  engineeringRole: EngineeringRoleReference
  status: ApplicationStatus
}

/** A candidate in the list: no phone, profile reference or internal notes. Applications newest first. */
export interface CandidateSummary {
  id: number
  fullName: string
  email: string
  applications: ApplicationSummary[]
  version: number
  createdAt: string
  updatedAt: string
}

export interface CandidateApplication {
  id: number
  engineeringRole: EngineeringRoleReference
  recruitmentReference: string | null
  /** A date without time (`YYYY-MM-DD`). */
  appliedOn: string
  status: ApplicationStatus
  createdAt: string
  updatedAt: string
}

/** HR only. `version` covers the applications too. */
export interface Candidate {
  id: number
  fullName: string
  email: string
  phone: string | null
  profileReference: string | null
  internalNotes: string | null
  applications: CandidateApplication[]
  version: number
  createdAt: string
  updatedAt: string
}

export interface CandidateQuery {
  search?: string
  engineeringRoleId?: number
  applicationStatus?: ApplicationStatus
  page?: number
}

/** Optional fields that are null are cleared. */
export interface CreateCandidateRequest {
  fullName: string
  email: string
  phone: string | null
  profileReference: string | null
  internalNotes: string | null
}

export interface UpdateCandidateRequest extends CreateCandidateRequest {
  version: number
}

export interface EngineeringRoleOption {
  id: number
  name: string
  active: boolean
}

/** The limits of the backend (`CandidateRules`, `EmailRules`). */
export const FULL_NAME_MAX_LENGTH = 200
export const EMAIL_MAX_LENGTH = 254
export const PHONE_MAX_LENGTH = 40
export const PROFILE_REFERENCE_MAX_LENGTH = 500
export const INTERNAL_NOTES_MAX_LENGTH = 4000

/** `EmailRules.PATTERN`: printable ASCII without spaces, an @ and a dot in the domain. */
export const EMAIL_PATTERN = /^[!-?A-~]+@[!-?A-~]+\.[!-?A-~]+$/

/** `CandidateRules.PHONE`, after the spaces around it are removed. */
export const PHONE_PATTERN = /^\+?[0-9 ()./-]*[0-9][0-9 ()./-]*$/

/** Marks an engineering role that was deactivated after it was chosen. */
export const INACTIVE_SUFFIX = ' (inactive)'

/** Only web addresses are shown as links; anything else, such as a `javascript:` address, stays text. */
export function isWebAddress(value: string): boolean {
  return /^https?:\/\/\S+$/i.test(value.trim())
}
