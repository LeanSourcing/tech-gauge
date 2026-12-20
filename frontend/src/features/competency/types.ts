import type { CompetencyCategory } from '../../shared/domain/competencyCategory'

export { CATEGORY_LABELS, COMPETENCY_CATEGORIES, type CompetencyCategory } from '../../shared/domain/competencyCategory'

/** `CompetencySummaryResponse`: a competency in a list, for every role. Never contains the evaluation criteria. */
export interface CompetencySummary {
  id: number
  name: string
  description: string | null
  category: CompetencyCategory
  active: boolean
  version: number
}

/** `CompetencyResponse`: the details, with the evaluation criteria. Technical administrators only. */
export interface Competency extends CompetencySummary {
  evaluationCriteria: string
}

export interface CompetencyQuery {
  search?: string
  active?: boolean
  category?: CompetencyCategory
  /** Starts at 0. */
  page: number
}

/** `CreateCompetencyRequest`. */
export interface CreateCompetencyRequest {
  name: string
  description: string | null
  category: CompetencyCategory
  evaluationCriteria: string
}

/** `UpdateCompetencyRequest`: replaces the editable fields; a `null` description clears it. */
export interface UpdateCompetencyRequest extends CreateCompetencyRequest {
  version: number
}

export const NAME_MAX_LENGTH = 100
export const DESCRIPTION_MAX_LENGTH = 2000
export const CRITERIA_MAX_LENGTH = 4000
