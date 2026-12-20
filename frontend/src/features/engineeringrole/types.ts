import type { Option } from '../../shared/api/options'
import type { CompetencyCategory } from '../../shared/domain/competencyCategory'

export type { Option, Options } from '../../shared/api/options'

/** `SeniorityLevelReference`: `active` is false when the level was deactivated after it was selected. */
export interface SeniorityLevelReference {
  id: number
  code: string
  name: string
  displayOrder: number
  active: boolean
}

/** `CompetencyReference`, without evaluation criteria: `active` is false when deactivated after selection. */
export interface CompetencyReference {
  id: number
  name: string
  category: CompetencyCategory
  active: boolean
}

/** `EngineeringRoleSummaryResponse`: a role in a list, without its competencies. */
export interface EngineeringRoleSummary {
  id: number
  name: string
  description: string | null
  seniorityLevel: SeniorityLevelReference
  defaultDurationMinutes: number
  active: boolean
  version: number
}

/** `RoleCompetencyResponse`. Scores use the 1-5 scale. */
export interface RoleCompetency {
  competency: CompetencyReference
  weight: number
  mandatory: boolean
  minimumScore: number | null
  expectedScore: number | null
}

/** `EngineeringRoleResponse`: the details, with the competencies in display order. */
export interface EngineeringRole extends EngineeringRoleSummary {
  totalWeight: number
  competencies: RoleCompetency[]
}

export interface EngineeringRoleQuery {
  search?: string
  active?: boolean
  seniorityLevelId?: string
  /** Starts at 0. */
  page: number
}

/** `CreateEngineeringRoleRequest`. New roles start inactive. */
export interface CreateEngineeringRoleRequest {
  name: string
  description: string | null
  seniorityLevelId: number
  defaultDurationMinutes: number
}

/** `UpdateEngineeringRoleRequest`: the role's own fields; status and competencies have their own requests. */
export interface UpdateEngineeringRoleRequest extends CreateEngineeringRoleRequest {
  version: number
}

/** `RoleCompetencyRequest`. */
export interface RoleCompetencyRequest {
  competencyId: number
  weight: number
  mandatory: boolean
  minimumScore: number | null
  expectedScore: number | null
}

/** `ReplaceRoleCompetenciesRequest`: the complete, ordered set; the order becomes the display order. */
export interface ReplaceRoleCompetenciesRequest {
  competencies: RoleCompetencyRequest[]
  version: number
}

/** A competency that can be added to a role, from the competency module's list. */
export interface CompetencyOption extends Option {
  category: CompetencyCategory
}

export const NAME_MAX_LENGTH = 100
export const DESCRIPTION_MAX_LENGTH = 2000
export const DURATION_MIN = 15
export const DURATION_MAX = 480
/** An active role's competency weights total exactly this; an inactive role's never more. */
export const REQUIRED_TOTAL_WEIGHT = 100
export const MAX_COMPETENCIES = 50
export const SCORES = [1, 2, 3, 4, 5] as const
