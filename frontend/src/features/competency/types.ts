/** `CompetencyCategory` from the backend: a fixed list. */
export const COMPETENCY_CATEGORIES = [
  'BACKEND',
  'FRONTEND',
  'DATA',
  'ARCHITECTURE',
  'CLOUD_DEVOPS',
  'SECURITY',
  'QUALITY',
  'LEADERSHIP',
  'SOFT_SKILLS',
] as const

export type CompetencyCategory = (typeof COMPETENCY_CATEGORIES)[number]

export const CATEGORY_LABELS: Record<CompetencyCategory, string> = {
  BACKEND: 'Backend',
  FRONTEND: 'Frontend',
  DATA: 'Data',
  ARCHITECTURE: 'Architecture',
  CLOUD_DEVOPS: 'Cloud and DevOps',
  SECURITY: 'Security',
  QUALITY: 'Quality',
  LEADERSHIP: 'Leadership',
  SOFT_SKILLS: 'Soft skills',
}

/** `CompetencySummaryResponse`: a competency in a list, for every role. Never contains the evaluation criteria. */
export interface CompetencySummary {
  id: string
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
