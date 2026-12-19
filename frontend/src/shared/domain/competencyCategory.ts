/**
 * `CompetencyCategory` from the backend: a fixed list. Shared because competencies and engineering roles both show
 * it, and features never import from each other.
 */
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
